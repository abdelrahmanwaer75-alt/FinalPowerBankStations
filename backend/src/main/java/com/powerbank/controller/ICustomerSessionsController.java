package com.powerbank.controller;

/** Behaviour of {@link CustomerSessionsController}, so collaborators depend on the contract and not the class. */
public interface ICustomerSessionsController {

    java.util.List<com.powerbank.dto.SessionResponse> sessions(org.springframework.security.core.Authentication p0, jakarta.servlet.http.HttpServletRequest p1);
    org.springframework.http.ResponseEntity<java.lang.Void> revokeSession(org.springframework.security.core.Authentication p0, java.lang.String p1);
    org.springframework.http.ResponseEntity<java.lang.Void> revokeOtherSessions(org.springframework.security.core.Authentication p0, jakarta.servlet.http.HttpServletRequest p1);
}
