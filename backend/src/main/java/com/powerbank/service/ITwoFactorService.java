package com.powerbank.service;

/** Behaviour of {@link TwoFactorService}, so collaborators depend on the contract and not the class. */
public interface ITwoFactorService {

    boolean isEnabled(long p0);
    long recoveryCodesLeft(long p0);
    com.powerbank.dto.TwoFactorSetupResponse reissueRecoveryCodes(long p0, java.lang.String p1);
    com.powerbank.dto.TwoFactorSetupResponse setup(long p0);
    com.powerbank.dto.TwoFactorSetupResponse enable(long p0, java.lang.String p1);
    void disable(long p0, java.lang.String p1);
}
