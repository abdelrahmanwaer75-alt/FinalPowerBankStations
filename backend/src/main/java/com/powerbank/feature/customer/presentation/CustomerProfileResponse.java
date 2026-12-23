package com.powerbank.feature.customer.presentation;

import java.time.Instant;

public record CustomerProfileResponse(
        Long id, String fullName, String email, String phone,
        String languagePreference, String themePreference, Instant createdAt,
        /** Bumped whenever the profile photo changes; null when there is no photo. */
        String avatarVersion,
        /** True only for the account that may switch the wallet on and off. */
        boolean superAdmin
) {}
