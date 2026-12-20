package com.powerbank.service;
import com.powerbank.security.IJwtService;
import com.powerbank.security.ITotpService;

import com.powerbank.dto.AuthResponse;
import com.powerbank.dto.LoginRequest;
import com.powerbank.dto.UserSummary;
import com.powerbank.entity.AccountStatus;
import com.powerbank.entity.UserAccount;
import com.powerbank.exception.ApiException;
import com.powerbank.repository.UserAccountRepository;
import com.powerbank.security.JwtService;
import com.powerbank.security.TotpService;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Getting an existing account in: the password, the second factor when it is on, and
 * the signed session that comes out of it.
 *
 * Which world a sign-in belongs to is decided here too: a staff account never signs in
 * on the site, and a customer account never signs in on the console.
 */
@Service
public class SignInService implements ISignInService {

    private final UserAccountRepository users;
    private final PasswordEncoder encoder;
    private final IJwtService jwt;
    private final ISessionService sessions;
    private final ITotpService totp;
    private final IRecoveryCodeService recoveryCodes;

    public SignInService(UserAccountRepository users, PasswordEncoder encoder, IJwtService jwt,
                         ISessionService sessions, ITotpService totp, IRecoveryCodeService recoveryCodes) {
        this.users = users;
        this.encoder = encoder;
        this.jwt = jwt;
        this.sessions = sessions;
        this.totp = totp;
        this.recoveryCodes = recoveryCodes;
    }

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

        user.setLastLoginAt(java.time.Instant.now());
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
    public AuthResponse signIn(UserAccount user, String ip, String userAgent) {
        String sessionId = sessions.open(user.getId(), ip, userAgent);
        return new AuthResponse(jwt.issue(user, sessionId), summary(user));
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

    private UserSummary summary(UserAccount u) {
        return new UserSummary(u.getId(), u.getFullName(), u.getEmail(), u.getAccountStatus().name());
    }
}
