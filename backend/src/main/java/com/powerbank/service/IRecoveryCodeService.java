package com.powerbank.service;

/** Behaviour of {@link RecoveryCodeService}, so collaborators depend on the contract and not the class. */
public interface IRecoveryCodeService {

    java.util.List<java.lang.String> issue(long p0);
    boolean consume(long p0, java.lang.String p1);
    long remaining(long p0);
    void clear(long p0);
}
