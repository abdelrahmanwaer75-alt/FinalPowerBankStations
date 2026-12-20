package com.powerbank.security;

/** Behaviour of {@link TotpService}, so collaborators depend on the contract and not the class. */
public interface ITotpService {

    java.lang.String newSecret();
    java.lang.String otpauthUri(java.lang.String p0, java.lang.String p1, java.lang.String p2);
    boolean verify(java.lang.String p0, java.lang.String p1);
}
