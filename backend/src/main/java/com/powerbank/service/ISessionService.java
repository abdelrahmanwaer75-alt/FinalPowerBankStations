package com.powerbank.service;

/** Behaviour of {@link SessionService}, so collaborators depend on the contract and not the class. */
public interface ISessionService {

    java.lang.String open(long p0, java.lang.String p1, java.lang.String p2);
    java.util.List<com.powerbank.dto.SessionResponse> list(long p0, java.lang.String p1);
    boolean isActive(java.lang.String p0);
    void touch(java.lang.String p0);
    void revoke(long p0, java.lang.String p1);
    void revokeAll(long p0, java.lang.String p1);
    void revokeEverySession(long p0);
}
