package com.powerbank.admin;

/** Behaviour of {@link AdminStationLanguageController}, so collaborators depend on the contract and not the class. */
public interface IAdminStationLanguageController {

    java.util.Map<java.lang.String, java.lang.Object> coverage(org.springframework.security.core.Authentication p0);
    java.util.Map<java.lang.String, java.lang.Object> fill(org.springframework.security.core.Authentication p0);
}
