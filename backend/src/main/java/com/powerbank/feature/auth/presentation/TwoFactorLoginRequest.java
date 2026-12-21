package com.powerbank.feature.auth.presentation;

import jakarta.validation.constraints.NotBlank;

public record TwoFactorLoginRequest(@NotBlank String challengeToken, @NotBlank String code) {}
