package com.powerbank.service;

import com.powerbank.dto.TwoFactorSetupResponse;
import com.powerbank.entity.UserAccount;
import com.powerbank.exception.ApiException;
import com.powerbank.repository.UserAccountRepository;
import com.powerbank.security.TotpService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/** Enrolling and switching off the authenticator code on an account. */
@Service
@Transactional
public class TwoFactorService {

    private final UserAccountRepository users;
    private final TotpService totp;

    public TwoFactorService(UserAccountRepository users, TotpService totp) {
        this.users = users;
        this.totp = totp;
    }

    @Transactional(readOnly = true)
    public boolean isEnabled(long userId) {
        return load(userId).isTwoFactorEnabled();
    }

    /**
     * Creates a secret but leaves two-factor off until the first code is confirmed, so a lost
     * scan does not lock the account out.
     */
    public TwoFactorSetupResponse setup(long userId) {
        UserAccount user = load(userId);
        String secret = totp.newSecret();
        user.setTotpSecret(secret);
        user.setTotpEnabledAt(null);
        return new TwoFactorSetupResponse(secret,
                totp.otpauthUri("PowerBank Stations", user.getEmail(), secret), false);
    }

    public TwoFactorSetupResponse enable(long userId, String code) {
        UserAccount user = load(userId);
        if (user.getTotpSecret() == null || user.getTotpSecret().isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "TWO_FACTOR_NOT_SET_UP",
                    "Start the setup first, then enter the code from your app.");
        }
        if (!totp.verify(user.getTotpSecret(), code)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "TWO_FACTOR_CODE",
                    "That code is not right. Check the app and try the current one.");
        }
        user.setTotpEnabledAt(Instant.now());
        return new TwoFactorSetupResponse(null,
                totp.otpauthUri("PowerBank Stations", user.getEmail(), user.getTotpSecret()), true);
    }

    public void disable(long userId, String code) {
        UserAccount user = load(userId);
        if (!user.isTwoFactorEnabled()) return;
        if (!totp.verify(user.getTotpSecret(), code)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "TWO_FACTOR_CODE",
                    "Enter a current code from your app to switch two-factor off.");
        }
        user.setTotpSecret(null);
        user.setTotpEnabledAt(null);
    }

    private UserAccount load(long userId) {
        return users.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "NOT_AUTHENTICATED", "Please sign in first"));
    }
}
