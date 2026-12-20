package com.powerbank.security;

/** Behaviour of {@link JwtService}, so collaborators depend on the contract and not the class. */
public interface IJwtService {

    java.lang.String issue(com.powerbank.entity.UserAccount p0);
    java.lang.String issue(com.powerbank.entity.UserAccount p0, java.lang.String p1);
    java.lang.String issueChallenge(com.powerbank.entity.UserAccount p0);
    java.lang.Long challengeUserId(java.lang.String p0);
    java.lang.String sessionIdFrom(java.lang.String p0);
    long userIdFrom(java.lang.String p0);
    int authVersionFrom(java.lang.String p0);
}
