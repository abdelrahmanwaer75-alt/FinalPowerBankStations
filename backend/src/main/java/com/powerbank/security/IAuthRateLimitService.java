package com.powerbank.security;

/** Behaviour of {@link AuthRateLimitService}, so collaborators depend on the contract and not the class. */
public interface IAuthRateLimitService {

    void check(java.lang.String p0, java.lang.String p1, java.lang.String p2, int p3, java.time.Duration p4);
}
