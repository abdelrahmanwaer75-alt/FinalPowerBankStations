package com.powerbank.feature.auth.presentation;
import com.powerbank.feature.customer.presentation.UserSummary;

/**
 * A normal sign-in returns a token. When the account has two-factor enabled the token is null and
 * twoFactorRequired is true, with a short-lived challengeToken the client exchanges for a real token
 * after entering its authenticator code.
 */
public record AuthResponse(String token, UserSummary user, boolean twoFactorRequired, String challengeToken) {
    public AuthResponse(String token, UserSummary user) {
        this(token, user, false, null);
    }
    public static AuthResponse challenge(String challengeToken) {
        return new AuthResponse(null, null, true, challengeToken);
    }
}
