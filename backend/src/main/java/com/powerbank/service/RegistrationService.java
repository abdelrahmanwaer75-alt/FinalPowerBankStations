package com.powerbank.service;

import com.powerbank.dto.ActionResponse;
import com.powerbank.dto.AuthResponse;
import com.powerbank.dto.IdentifierRequest;
import com.powerbank.dto.RegisterRequest;
import com.powerbank.dto.RegisterStartResponse;
import com.powerbank.dto.VerificationRequest;
import com.powerbank.entity.AccountStatus;
import com.powerbank.entity.AuthToken;
import com.powerbank.entity.AuthTokenPurpose;
import com.powerbank.entity.PendingRegistration;
import com.powerbank.entity.UserAccount;
import com.powerbank.exception.ApiException;
import com.powerbank.repository.AuthTokenRepository;
import com.powerbank.repository.PendingRegistrationRepository;
import com.powerbank.repository.UserAccountRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

/**
 * Turning a stranger into an account: the code that proves the address, and the
 * account row that appears only once that code comes back.
 */
@Service
public class RegistrationService implements IRegistrationService {

    private final UserAccountRepository users;
    private final PendingRegistrationRepository pendings;
    private final AuthTokenRepository authTokens;
    private final IAuthCodeDeliveryService codeDelivery;
    private final PasswordEncoder encoder;
    private final ILoyaltyService loyalty;
    private final IVerificationCodes codes;
    private final ICustomerLookup lookup;
    private final ISignInService signIn;

    public RegistrationService(UserAccountRepository users, PendingRegistrationRepository pendings,
                               AuthTokenRepository authTokens, IAuthCodeDeliveryService codeDelivery,
                               PasswordEncoder encoder, ILoyaltyService loyalty, IVerificationCodes codes,
                               ICustomerLookup lookup, ISignInService signIn) {
        this.users = users;
        this.pendings = pendings;
        this.authTokens = authTokens;
        this.codeDelivery = codeDelivery;
        this.encoder = encoder;
        this.loyalty = loyalty;
        this.codes = codes;
        this.lookup = lookup;
        this.signIn = signIn;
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
        UserAccount sameEmail = lookup.customerWithEmail(email).orElse(null);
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

        String code = VerificationCodes.newCode();
        pending.setCodeHash(VerificationCodes.hash(code));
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
    public AuthResponse verify(VerificationRequest request) {
        String identifier = request.identifier().trim();
        if (identifier.contains("@")) {
            PendingRegistration pending = pendings.findByEmailIgnoreCase(identifier.toLowerCase()).orElse(null);
            if (pending != null) {
                return activatePendingRegistration(pending, request.code());
            }
        }
        UserAccount user = lookup.userFor(identifier);
        codes.consume(user, AuthTokenPurpose.VERIFY_ACCOUNT, request.code());
        user.setAccountStatus(AccountStatus.ACTIVE);
        user.setEmailVerifiedAt(Instant.now());
        return signIn.signIn(user, null, null);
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
        UserAccount user = lookup.findUser(identifier).orElse(null);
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
        codes.issue(user, AuthTokenPurpose.VERIFY_ACCOUNT);
        return new ActionResponse("A new verification code was issued.");
    }

    /** Turns a confirmed pending signup into a real account and signs it in. */
    private AuthResponse activatePendingRegistration(PendingRegistration pending, String code) {
        Instant now = Instant.now();
        if (pending.getExpiresAt() == null || pending.getExpiresAt().isBefore(now)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CODE", "This code is invalid or has expired.");
        }
        if (!VerificationCodes.hash(code == null ? "" : code.trim()).equals(pending.getCodeHash())) {
            pending.setAttempts(pending.getAttempts() + 1);
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CODE", "This code is invalid or has expired.");
        }
        UserAccount existing = lookup.customerWithEmail(pending.getEmail()).orElse(null);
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
        return signIn.signIn(user, null, null);
    }

    private void resendPendingCode(PendingRegistration pending) {
        Instant now = Instant.now();
        if (pending.getCreatedAt() != null && pending.getCreatedAt().plusSeconds(60).isAfter(now)) {
            long seconds = Math.max(1, Duration.between(now, pending.getCreatedAt().plusSeconds(60)).toSeconds() + 1);
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RESEND_COOLDOWN",
                    "Please wait " + seconds + " seconds before requesting another verification code.");
        }
        String code = VerificationCodes.newCode();
        pending.setCodeHash(VerificationCodes.hash(code));
        pending.setAttempts(0);
        pending.setCreatedAt(now);
        pending.setExpiresAt(now.plus(Duration.ofMinutes(10)));
        pendings.save(pending);
        codeDelivery.deliverTo(pending.getEmail(), pending.getFullName(), "account verification", code);
    }
}
