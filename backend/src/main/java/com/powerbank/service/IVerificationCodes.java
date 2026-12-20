package com.powerbank.service;

/** Behaviour of {@link VerificationCodes}, so collaborators depend on the contract and not the class. */
public interface IVerificationCodes {

    void issue(com.powerbank.entity.UserAccount p0, com.powerbank.entity.AuthTokenPurpose p1);
    void consume(com.powerbank.entity.UserAccount p0, com.powerbank.entity.AuthTokenPurpose p1, java.lang.String p2);
}
