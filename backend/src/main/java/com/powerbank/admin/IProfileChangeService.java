package com.powerbank.admin;

/** Behaviour of {@link ProfileChangeService}, so collaborators depend on the contract and not the class. */
public interface IProfileChangeService {

    java.util.List<java.util.Map<java.lang.String, java.lang.Object>> mine(long p0);
    java.util.Map<java.lang.String, java.lang.Object> startEmailChange(long p0, java.lang.String p1);
    java.util.Map<java.lang.String, java.lang.Object> verifyEmailChange(long p0, java.lang.String p1);
    java.util.Map<java.lang.String, java.lang.Object> changeName(long p0, java.lang.String p1);
    java.util.Map<java.lang.String, java.lang.Object> changeMobile(long p0, java.lang.String p1);
    java.util.Map<java.lang.String, java.lang.Object> changeRole(long p0, java.lang.String p1);
    java.util.List<java.util.Map<java.lang.String, java.lang.Object>> pending(long p0);
    java.util.Map<java.lang.String, java.lang.Object> decide(long p0, long p1, boolean p2, java.lang.String p3);
}
