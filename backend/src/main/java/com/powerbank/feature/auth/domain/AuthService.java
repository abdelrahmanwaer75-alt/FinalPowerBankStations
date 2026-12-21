package com.powerbank.feature.auth.domain;

import com.powerbank.feature.auth.presentation.AuthResponse;
import com.powerbank.shared.web.ActionResponse;
import com.powerbank.feature.auth.presentation.IdentifierRequest;
import com.powerbank.feature.auth.presentation.LoginRequest;
import com.powerbank.feature.auth.presentation.RegisterRequest;
import com.powerbank.feature.auth.presentation.RegisterStartResponse;
import com.powerbank.feature.auth.presentation.ResetPasswordRequest;
import com.powerbank.feature.customer.presentation.UserSummary;
import com.powerbank.feature.auth.presentation.VerificationRequest;
import com.powerbank.feature.customer.data.AccountStatus;
import com.powerbank.feature.auth.data.AuthToken;
import com.powerbank.feature.auth.data.AuthTokenPurpose;
import com.powerbank.feature.auth.data.PendingRegistration;
import com.powerbank.feature.customer.data.UserAccount;
import com.powerbank.exception.ApiException;
import com.powerbank.feature.auth.data.AuthTokenRepository;
import com.powerbank.feature.auth.data.PendingRegistrationRepository;
import com.powerbank.feature.customer.data.UserAccountRepository;
import com.powerbank.security.JwtService;
import com.powerbank.security.TotpService;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.Duration;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.nio.charset.StandardCharsets;
import com.powerbank.shared.loyalty.LoyaltyService;

@Service
public class AuthService {

    private final UserAccountRepository users;
    private final AuthTokenRepository authTokens;
    private final PendingRegistrationRepository pendings;
    private final AuthCodeDeliveryService codeDelivery;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final SessionService sessions;
    private final TotpService totp;
    private final RecoveryCodeService recoveryCodes;
    private final LoyaltyService loyalty;

    public AuthService(UserAccountRepository users, AuthTokenRepository authTokens,
                       PendingRegistrationRepository pendings, AuthCodeDeliveryService codeDelivery,
                       PasswordEncoder encoder, JwtService jwt, SessionService sessions, TotpService totp,
                       RecoveryCodeService recoveryCodes, LoyaltyService loyalty) {
        this.users = users;
        this.authTokens = authTokens;
        this.pendings = pendings;
        this.codeDelivery = codeDelivery;
        this.encoder = encoder;
        this.jwt = jwt;
        this.sessions = sessions;
        this.totp = totp;
        this.recoveryCodes = recoveryCodes;
        this.loyalty = loyalty;
    }

    /**
     * Step one of a signup. Nothing is written to users here: the request is parked in
     * pending_registrations and the emailed code is the only way to turn it into an account.
     */
    @Transactional
    public RegisterStartResponse register(RegisterRequest req) {
        String email = req.email().trim().toLowerCase();
        String phone = req.phone() == null || req.phone().isBlank() ? null : req.phone().trim();

        // Only the customer world matters here: a staff account with this address does not block a customer.
        // A deleted account does not block it either: signing up again is how that person comes back.
        UserAccount sameEmail = customerWithEmail(email).orElse(null);
        if (sameEmail != null && !sameEmail.isDeleted()) {
            throw new ApiException(HttpStatus.CONFLICT, "EMAIL_TAKEN", "This email is already registered");
        }
        if (phone != null && users.existsByPhone(phone)) {
            UserAccount phoneOwner = users.findByPhone(phone).orElse(null);
            if (phoneOwner == null || !phoneOwner.isDeleted() || sameEmail == null || phoneOwner.getId() != sameEmail.getId()) {
                throw new ApiException(HttpStatus.CONFLICT, "PHONE_TAKEN", "This phone number is already registered");
            }
        }

        Instant now = Instant.now();
        PendingRegistration pending = pendings.findByEmailIgnoreCase(email).orElse(null);
        if (pending != null) {
            if (pending.getCreatedAt() != null && pending.getCreatedAt().plusSeconds(60).isAfter(now)) {
                long seconds = Math.max(1, Duration.between(now, pending.getCreatedAt().plusSeconds(60)).toSeconds() + 1);
                throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RESEND_COOLDOWN",
                        "Please wait " + seconds + " seconds before requesting another verification code.");
            }
            pending.setFullName(req.fullName().trim());
            pending.setPhone(phone);
            pending.setPasswordHash(encoder.encode(req.password()));
        } else {
            pending = new PendingRegistration(req.fullName().trim(), email, phone, encoder.encode(req.password()));
        }

        String code = newCode();
        pending.setCodeHash(hash(code));
        pending.setReferralCode(req.referralCode() == null ? null : req.referralCode().trim().toUpperCase());
        pending.setAttempts(0);
        pending.setCreatedAt(now);
        pending.setExpiresAt(now.plus(Duration.ofMinutes(10)));
        pendings.save(pending);

        codeDelivery.deliverTo(email, pending.getFullName(), "account verification", code);

        return new RegisterStartResponse("PENDING_VERIFICATION", email,
                "We sent a 6-digit code to " + email + ". Enter it to finish creating your account.");
    }

    @Transactional
    public AuthResponse login(LoginRequest req) {
        return login(req, null, null);
    }

    public AuthResponse login(LoginRequest req, String ip, String userAgent) {
        String identifier = req.email().trim();
        String space = req.space() == null || req.space().isBlank()
                ? "CUSTOMER" : req.space().trim().toUpperCase();
        UserAccount user = resolveForSpace(identifier, req.password(), space);

        if (user.isDeleted()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_DELETED",
                    "This account was deleted. Sign up again with the same email to bring it back.");
        }
        if (user.getAccountStatus() == AccountStatus.PENDING_VERIFICATION) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_NOT_VERIFIED",
                    "This account is not verified yet. Enter the code we emailed you to finish.");
        }
        if (user.getAccountStatus() != AccountStatus.ACTIVE) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_NOT_ACTIVE",
                    "This account is not active. Contact support.");
        }

        user.setLastLoginAt(Instant.now());
        if (user.isTwoFactorEnabled()) {
            // The password is right, but this account needs its authenticator code before a token exists.
            return AuthResponse.challenge(jwt.issueChallenge(user));
        }
        return signIn(user, ip, userAgent);
    }

    /** Exchanges a challenge token and a valid authenticator code for a real token. */
    @Transactional
    public AuthResponse loginWithTwoFactor(String challengeToken, String code, String ip, String userAgent) {
        Long userId;
        try {
            userId = jwt.challengeUserId(challengeToken);
        } catch (RuntimeException e) {
            userId = null;
        }
        if (userId == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "TWO_FACTOR_EXPIRED",
                    "That sign-in took too long. Enter your password again.");
        }
        UserAccount user = users.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "BAD_CREDENTIALS", "Sign in again"));
        if (!user.isTwoFactorEnabled()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "TWO_FACTOR_OFF", "Sign in again.");
        }
        boolean authenticator = totp.verify(user.getTotpSecret(), code);
        // A recovery code is the way back in when the phone is gone; it works once.
        boolean recovered = !authenticator && recoveryCodes.consume(user.getId(), code);
        if (!authenticator && !recovered) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "TWO_FACTOR_CODE",
                    "That code is not right. Check your authenticator app and try again.");
        }
        return signIn(user, ip, userAgent);
    }

    /** Opens a session row and signs the token with it, so this device can be revoked on its own. */
    private AuthResponse signIn(UserAccount user, String ip, String userAgent) {
        String sessionId = sessions.open(user.getId(), ip, userAgent);
        return new AuthResponse(jwt.issue(user, sessionId), summary(user));
    }

    @Transactional
    public AuthResponse verify(VerificationRequest request) {
        String identifier = request.identifier().trim();
        if (identifier.contains("@")) {
            PendingRegistration pending = pendings.findByEmailIgnoreCase(identifier.toLowerCase()).orElse(null);
            if (pending != null) {
                return activatePendingRegistration(pending, request.code());
            }
        }
        UserAccount user = userFor(identifier);
        consumeCode(user, AuthTokenPurpose.VERIFY_ACCOUNT, request.code());
        user.setAccountStatus(AccountStatus.ACTIVE);
        user.setEmailVerifiedAt(Instant.now());
        return signIn(user, null, null);
    }

    @Transactional
    public ActionResponse resendVerification(IdentifierRequest request) {
        String identifier = request.identifier().trim();
        if (identifier.contains("@")) {
            PendingRegistration pending = pendings.findByEmailIgnoreCase(identifier.toLowerCase()).orElse(null);
            if (pending != null) {
                resendPendingCode(pending);
                return new ActionResponse("A new verification code was issued.");
            }
        }
        UserAccount user = findUser(identifier).orElse(null);
        if (user == null || user.getAccountStatus() == AccountStatus.ACTIVE)
            return new ActionResponse("If this account needs verification, a code was issued.");
        Instant now = Instant.now();
        authTokens.findFirstByUserAndPurposeOrderByCreatedAtDesc(user, AuthTokenPurpose.VERIFY_ACCOUNT)
                .map(AuthToken::getCreatedAt)
                .filter(createdAt -> createdAt != null && createdAt.plusSeconds(60).isAfter(now))
                .ifPresent(retryAt -> {
                    long seconds = Math.max(1, Duration.between(now, retryAt.plusSeconds(60)).toSeconds() + 1);
                    throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RESEND_COOLDOWN",
                            "Please wait " + seconds + " seconds before requesting another verification code.");
                });
        issueCode(user, AuthTokenPurpose.VERIFY_ACCOUNT);
        return new ActionResponse("A new verification code was issued.");
    }

    @Transactional
    public ActionResponse requestPasswordReset(IdentifierRequest request) {
        findUser(request.identifier()).ifPresent(user -> issueCode(user, AuthTokenPurpose.RESET_PASSWORD));
        return new ActionResponse("If this account exists, a recovery code was issued.");
    }

    /** Issues the first password setup code after a Super Admin approves a staff account. */
    @Transactional
    public void issuePasswordSetupCode(long userId) {
        UserAccount user = users.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Account not found."));
        issueCode(user, AuthTokenPurpose.RESET_PASSWORD);
    }

    @Transactional
    public ActionResponse resetPassword(ResetPasswordRequest request) {
        UserAccount user = userFor(request.identifier());
        consumeCode(user, AuthTokenPurpose.RESET_PASSWORD, request.code());
        user.setPasswordHash(encoder.encode(request.newPassword()));
        user.revokeSessions();
        return new ActionResponse("Your password was updated. You can now sign in.");
    }

    @Transactional
    public void logout(long userId) {
        users.findById(userId).ifPresent(UserAccount::revokeSessions);
    }

    /** Turns a confirmed pending signup into a real account and signs it in. */
    private AuthResponse activatePendingRegistration(PendingRegistration pending, String code) {
        Instant now = Instant.now();
        if (pending.getExpiresAt() == null || pending.getExpiresAt().isBefore(now)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CODE", "This code is invalid or has expired.");
        }
        if (!hash(code == null ? "" : code.trim()).equals(pending.getCodeHash())) {
            pending.setAttempts(pending.getAttempts() + 1);
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CODE", "This code is invalid or has expired.");
        }
        UserAccount existing = customerWithEmail(pending.getEmail()).orElse(null);
        if (existing != null && !existing.isDeleted()) {
            pendings.delete(pending);
            throw new ApiException(HttpStatus.CONFLICT, "EMAIL_TAKEN", "This email is already registered");
        }
        UserAccount user;
        if (existing != null) {
            // The same person, coming back: same row, same rentals, same wallet and points.
            user = existing;
            user.setFullName(pending.getFullName());
            user.setPhone(pending.getPhone());
            user.setPasswordHash(pending.getPasswordHash());
            user.setDeletedAt(null);
            user.setAccountStatus(AccountStatus.ACTIVE);
            user.setEmailVerifiedAt(now);
            user.revokeSessions();
            users.save(user);
        } else {
            user = new UserAccount(pending.getFullName(), pending.getEmail(), pending.getPhone(), pending.getPasswordHash());
            user.setSpace("CUSTOMER");
            user.setAccountStatus(AccountStatus.ACTIVE);
            user.setEmailVerifiedAt(now);
            users.save(user);
        }
        // Whoever invited this account is recorded now, and rewarded after its first rental.
        loyalty.applyReferral(user.getId(), pending.getReferralCode());
        pendings.delete(pending);
        return signIn(user, null, null);
    }

    private void resendPendingCode(PendingRegistration pending) {
        Instant now = Instant.now();
        if (pending.getCreatedAt() != null && pending.getCreatedAt().plusSeconds(60).isAfter(now)) {
            long seconds = Math.max(1, Duration.between(now, pending.getCreatedAt().plusSeconds(60)).toSeconds() + 1);
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RESEND_COOLDOWN",
                    "Please wait " + seconds + " seconds before requesting another verification code.");
        }
        String code = newCode();
        pending.setCodeHash(hash(code));
        pending.setAttempts(0);
        pending.setCreatedAt(now);
        pending.setExpiresAt(now.plus(Duration.ofMinutes(10)));
        pendings.save(pending);
        codeDelivery.deliverTo(pending.getEmail(), pending.getFullName(), "account verification", code);
    }

    private static String newCode() {
        return String.format("%06d", new SecureRandom().nextInt(1_000_000));
    }

    private void issueCode(UserAccount user, AuthTokenPurpose purpose) {
        Instant now = Instant.now();
        authTokens.findAllByUserAndPurposeAndUsedAtIsNull(user, purpose).forEach(token -> token.markUsed(now));
        String code = newCode();
        authTokens.save(new AuthToken(user, purpose, hash(code), now.plus(Duration.ofMinutes(10))));
        codeDelivery.deliver(user, purpose, code);
    }

    private void consumeCode(UserAccount user, AuthTokenPurpose purpose, String code) {
        AuthToken token = authTokens.findFirstByUserAndPurposeAndTokenHashAndUsedAtIsNullOrderByExpiresAtDesc(user, purpose, hash(code))
                .filter(t -> t.getExpiresAt().isAfter(Instant.now()))
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CODE", "This code is invalid or has expired."));
        token.markUsed(Instant.now());
    }

    private UserAccount userFor(String identifier) {
        return findUser(identifier).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "No account matches this email or phone number."));
    }

    /**
     * Finds the account in the world this sign-in belongs to.
     *
     * When the password is right for the same address in the other world, say which
     * door this account belongs to instead of calling the password wrong: a staff
     * member opening the customer site looks like a broken account otherwise.
     */
    private UserAccount resolveForSpace(String identifier, String password, String space) {
        java.util.List<UserAccount> candidates = identifier.contains("@")
                ? users.findAllByEmailIgnoreCaseOrderBySpaceAscIdAsc(identifier)
                : users.findByPhone(identifier).map(java.util.List::of).orElseGet(java.util.List::of);
        java.util.Optional<UserAccount> here = candidates.stream()
                .filter(u -> space.equalsIgnoreCase(u.getSpace()))
                .filter(u -> encoder.matches(password, u.getPasswordHash()))
                .findFirst();
        if (here.isPresent()) return here.get();
        boolean inOtherWorld = candidates.stream()
                .filter(u -> !space.equalsIgnoreCase(u.getSpace()))
                .anyMatch(u -> encoder.matches(password, u.getPasswordHash()));
        if (inOtherWorld) {
            if ("CUSTOMER".equals(space)) {
                throw new ApiException(HttpStatus.FORBIDDEN, "STAFF_ACCOUNT",
                        "This is a staff account. Staff sign in at the admin console. To rent, create a customer account with the same email.");
            }
            throw new ApiException(HttpStatus.FORBIDDEN, "CUSTOMER_ACCOUNT",
                    "This is a customer account. Sign in on the site, not the admin console.");
        }
        throw new ApiException(HttpStatus.UNAUTHORIZED, "BAD_CREDENTIALS",
                "Incorrect email or phone number, or password");
    }

    /**
     * One address can belong to a customer account and a staff account. The customer row
     * is tried first, so a staff member who also rents keeps signing in as themselves.
     */
    private java.util.Optional<UserAccount> bestMatch(java.util.List<UserAccount> candidates, String password,
                                                     String space) {
        // One login is one world: a staff account never signs in on the site, and a
        // customer account never signs in on the console.
        return candidates.stream()
                .filter(u -> space.equalsIgnoreCase(u.getSpace()))
                .filter(u -> encoder.matches(password, u.getPasswordHash()))
                .findFirst();
    }

    private java.util.Optional<UserAccount> customerWithEmail(String email) {
        return users.findAllByEmailIgnoreCaseOrderBySpaceAscIdAsc(email).stream()
                .filter(u -> "CUSTOMER".equalsIgnoreCase(u.getSpace()))
                .findFirst();
    }

    private java.util.Optional<UserAccount> findUser(String rawIdentifier) {
        String identifier = rawIdentifier.trim();
        if (!identifier.contains("@")) return users.findByPhone(identifier);
        return users.findAllByEmailIgnoreCaseOrderBySpaceAscIdAsc(identifier.toLowerCase()).stream()
                .filter(u -> "CUSTOMER".equalsIgnoreCase(u.getSpace()))
                .findFirst();
    }

    private static String hash(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(digest);
        } catch (java.security.NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }

    private UserSummary summary(UserAccount u) {
        return new UserSummary(u.getId(), u.getFullName(), u.getEmail(), u.getAccountStatus().name());
    }
}
