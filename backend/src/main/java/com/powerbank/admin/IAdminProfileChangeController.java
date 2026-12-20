package com.powerbank.admin;

/** Behaviour of {@link AdminProfileChangeController}, so collaborators depend on the contract and not the class. */
public interface IAdminProfileChangeController {

    java.util.List<java.util.Map<java.lang.String, java.lang.Object>> mine(org.springframework.security.core.Authentication p0);
    java.util.Map<java.lang.String, java.lang.Object> startEmail(org.springframework.security.core.Authentication p0, java.util.Map<java.lang.String, java.lang.String> p1);
    java.util.Map<java.lang.String, java.lang.Object> verifyEmail(org.springframework.security.core.Authentication p0, java.util.Map<java.lang.String, java.lang.String> p1);
    java.util.Map<java.lang.String, java.lang.Object> mobile(org.springframework.security.core.Authentication p0, java.util.Map<java.lang.String, java.lang.String> p1);
    java.util.Map<java.lang.String, java.lang.Object> role(org.springframework.security.core.Authentication p0, java.util.Map<java.lang.String, java.lang.String> p1);
    java.util.Map<java.lang.String, java.lang.Object> name(org.springframework.security.core.Authentication p0, java.util.Map<java.lang.String, java.lang.String> p1);
    java.util.List<java.util.Map<java.lang.String, java.lang.Object>> pending(org.springframework.security.core.Authentication p0);
    java.util.Map<java.lang.String, java.lang.Object> approve(org.springframework.security.core.Authentication p0, long p1, java.util.Map<java.lang.String, java.lang.String> p2);
    java.util.Map<java.lang.String, java.lang.Object> reject(org.springframework.security.core.Authentication p0, long p1, java.util.Map<java.lang.String, java.lang.String> p2);
}
