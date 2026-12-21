package com.powerbank.feature.auth.presentation;

import java.util.List;

/**
 * secret and otpauthUri are shown once, while the admin scans them into an authenticator app.
 * recoveryCodes is filled exactly once, when the account turns two-factor on.
 */
public record TwoFactorSetupResponse(String secret, String otpauthUri, boolean enabled,
                                     List<String> recoveryCodes, long recoveryCodesLeft) {
    public TwoFactorSetupResponse(String secret, String otpauthUri, boolean enabled) {
        this(secret, otpauthUri, enabled, List.of(), 0);
    }
}
