package com.powerbank.dto;

/** secret and otpauthUri are shown once, while the admin scans them into an authenticator app. */
public record TwoFactorSetupResponse(String secret, String otpauthUri, boolean enabled) {}
