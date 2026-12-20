package com.powerbank.service;

/** Behaviour of {@link PasswordResetService}, so collaborators depend on the contract and not the class. */
public interface IPasswordResetService {

    com.powerbank.dto.ActionResponse requestPasswordReset(com.powerbank.dto.IdentifierRequest p0);
    void issuePasswordSetupCode(long p0);
    com.powerbank.dto.ActionResponse resetPassword(com.powerbank.dto.ResetPasswordRequest p0);
}
