package com.powerbank.service;

/** Behaviour of {@link SignInService}, so collaborators depend on the contract and not the class. */
public interface ISignInService {

    com.powerbank.dto.AuthResponse login(com.powerbank.dto.LoginRequest p0);
    com.powerbank.dto.AuthResponse login(com.powerbank.dto.LoginRequest p0, java.lang.String p1, java.lang.String p2);
    com.powerbank.dto.AuthResponse loginWithTwoFactor(java.lang.String p0, java.lang.String p1, java.lang.String p2, java.lang.String p3);
    com.powerbank.dto.AuthResponse signIn(com.powerbank.entity.UserAccount p0, java.lang.String p1, java.lang.String p2);
}
