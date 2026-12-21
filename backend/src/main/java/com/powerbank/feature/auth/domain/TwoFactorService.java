package com.powerbank.feature.auth.domain;

import com.powerbank.feature.auth.presentation.TwoFactorSetupResponse;
import com.powerbank.feature.customer.data.UserAccount;
import com.powerbank.exception.ApiException;
import com.powerbank.feature.customer.data.UserAccountRepository;
import com.powerbank.security.TotpService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import com.powerbank.feature.station.data.PowerBank;

/** Enrolling and switching off the authenticator code on an account. */
@Service
@Transactional
public class TwoFactorService {

    private final UserAccountRepository users;
    private final TotpService totp;
    private final RecoveryCodeService recoveryCodes;

    public TwoFactorService(UserAccountRepository users, TotpService totp, RecoveryCodeService recoveryCodes) {
        this.users = users;
        this.totp = totp;
        this.recoveryCodes = recoveryCodes;
    }

    @Transactional(readOnly = true)
    public boolean isEnabled(long userId) {
        return load(userId).isTwoFactorEnabled();
    }

    @Transactional(readOnly = true)
    public long recoveryCodesLeft(long userId) {
        return recoveryCodes.remaining(userId);
    }

    /** A fresh set, shown once. Requires a current code, so a borrowed session cannot mint codes. */
    public TwoFactorSetupResponse reissueRecoveryCodes(long userId, String code) {
        UserAccount user = load(userId);
        if (!user.isTwoFactorEnabled()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "TWO_FACTOR_OFF",
                    "Turn two-factor on first.");
        }
        if (!totp.verify(user.getTotpSecret(), code)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "TWO_FACTOR_CODE",
                    "Enter a current code from your app to get new recovery codes.");
        }
        java.util.List<String> codes = recoveryCodes.issue(userId);
        return new TwoFactorSetupResponse(null, null, true, codes, codes.size());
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
        // The codes are the way back in if the phone is lost, so they are handed over exactly once.
        java.util.List<String> codes = recoveryCodes.issue(userId);
        return new TwoFactorSetupResponse(null,
                totp.otpauthUri("PowerBank Stations", user.getEmail(), user.getTotpSecret()), true,
                codes, codes.size());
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
        recoveryCodes.clear(userId);
    }

    private UserAccount load(long userId) {
        return users.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "NOT_AUTHENTICATED", "Please sign in first"));
    }
}
