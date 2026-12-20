package com.powerbank.service;

/** Behaviour of {@link RegistrationService}, so collaborators depend on the contract and not the class. */
public interface IRegistrationService {

    com.powerbank.dto.RegisterStartResponse register(com.powerbank.dto.RegisterRequest p0);
    com.powerbank.dto.AuthResponse verify(com.powerbank.dto.VerificationRequest p0);
    com.powerbank.dto.ActionResponse resendVerification(com.powerbank.dto.IdentifierRequest p0);
}
