package com.powerbank.controller;

/** Behaviour of {@link CustomerTwoFactorController}, so collaborators depend on the contract and not the class. */
public interface ICustomerTwoFactorController {

    com.powerbank.dto.TwoFactorSetupResponse twoFactorState(org.springframework.security.core.Authentication p0);
    com.powerbank.dto.TwoFactorSetupResponse reissueRecoveryCodes(org.springframework.security.core.Authentication p0, com.powerbank.dto.TwoFactorCodeRequest p1);
    com.powerbank.dto.TwoFactorSetupResponse setupTwoFactor(org.springframework.security.core.Authentication p0);
    com.powerbank.dto.TwoFactorSetupResponse enableTwoFactor(org.springframework.security.core.Authentication p0, com.powerbank.dto.TwoFactorCodeRequest p1);
    com.powerbank.dto.ActionResponse disableTwoFactor(org.springframework.security.core.Authentication p0, com.powerbank.dto.TwoFactorCodeRequest p1);
}
