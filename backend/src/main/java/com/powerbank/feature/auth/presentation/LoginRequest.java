package com.powerbank.feature.auth.presentation;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @NotBlank @Size(max = 190) String email,
        @NotBlank @Size(max = 72) String password,
        /** CUSTOMER for the site, STAFF for the console. One login belongs to one world only. */
        @Size(max = 20) String space
) {}
