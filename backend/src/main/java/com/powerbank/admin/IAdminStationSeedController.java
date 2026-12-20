package com.powerbank.admin;

/** Behaviour of {@link AdminStationSeedController}, so collaborators depend on the contract and not the class. */
public interface IAdminStationSeedController {

    java.util.Map<java.lang.String, java.lang.Object> preview(org.springframework.security.core.Authentication p0);
    java.util.Map<java.lang.String, java.lang.Object> status(org.springframework.security.core.Authentication p0, java.lang.String p1);
    java.util.Map<java.lang.String, java.lang.Object> run(org.springframework.security.core.Authentication p0, java.lang.String p1);
    java.util.Map<java.lang.String, java.lang.Object> thinPreview(org.springframework.security.core.Authentication p0, int p1);
    java.util.Map<java.lang.String, java.lang.Object> thin(org.springframework.security.core.Authentication p0, int p1, boolean p2);
    java.util.Map<java.lang.String, java.lang.Object> remove(org.springframework.security.core.Authentication p0, java.lang.String p1);
}
