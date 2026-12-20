package com.powerbank.service;

import com.powerbank.entity.AuthToken;
import com.powerbank.entity.AuthTokenPurpose;
import com.powerbank.entity.UserAccount;
import com.powerbank.exception.ApiException;
import com.powerbank.repository.AuthTokenRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;

/**
 * The six-digit codes that prove an address: one is made here, stored hashed, and
 * spent once. Signup verification and password recovery both go through this class,
 * so the lifetime, the hashing and the single use are written in one place.
 */
@Component
public class VerificationCodes implements IVerificationCodes {

    private final AuthTokenRepository authTokens;
    private final IAuthCodeDeliveryService codeDelivery;

    public VerificationCodes(AuthTokenRepository authTokens, IAuthCodeDeliveryService codeDelivery) {
        this.authTokens = authTokens;
        this.codeDelivery = codeDelivery;
    }

    /** Issues a fresh code for a purpose and retires the unused ones before it. */
    public void issue(UserAccount user, AuthTokenPurpose purpose) {
        Instant now = Instant.now();
        authTokens.findAllByUserAndPurposeAndUsedAtIsNull(user, purpose).forEach(token -> token.markUsed(now));
        String code = newCode();
        authTokens.save(new AuthToken(user, purpose, hash(code), now.plus(Duration.ofMinutes(10))));
        codeDelivery.deliver(user, purpose, code);
    }

    /** Spends the newest unexpired code of this purpose, or refuses. */
    public void consume(UserAccount user, AuthTokenPurpose purpose, String code) {
        AuthToken token = authTokens
                .findFirstByUserAndPurposeAndTokenHashAndUsedAtIsNullOrderByExpiresAtDesc(user, purpose, hash(code))
                .filter(t -> t.getExpiresAt().isAfter(Instant.now()))
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CODE",
                        "This code is invalid or has expired."));
        token.markUsed(Instant.now());
    }

    public static String newCode() {
        return String.format("%06d", new SecureRandom().nextInt(1_000_000));
    }

    public static String hash(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(digest);
        } catch (java.security.NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }
}
