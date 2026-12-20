package com.powerbank.admin;

/** Behaviour of {@link AdminCustomersController}, so collaborators depend on the contract and not the class. */
public interface IAdminCustomersController {

    java.util.Map<java.lang.String, java.lang.Object> delete(org.springframework.security.core.Authentication p0, long p1);
    java.util.Map<java.lang.String, java.lang.Object> overview(org.springframework.security.core.Authentication p0, java.lang.String p1, int p2, int p3);
}
