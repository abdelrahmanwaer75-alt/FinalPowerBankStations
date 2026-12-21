package com.powerbank.feature.auth.presentation;

/** Returned by /api/auth/register: the code is on its way, no account exists yet. */
public record RegisterStartResponse(String status, String identifier, String message) {}
