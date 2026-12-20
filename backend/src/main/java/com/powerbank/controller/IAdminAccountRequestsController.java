package com.powerbank.controller;

/** Behaviour of {@link AdminAccountRequestsController}, so collaborators depend on the contract and not the class. */
public interface IAdminAccountRequestsController {

    com.powerbank.dto.AdminAccountRequestsResponse accountRequests(org.springframework.security.core.Authentication p0);
    org.springframework.http.ResponseEntity<com.powerbank.dto.AdminAccountRequestRow> createAccountRequest(org.springframework.security.core.Authentication p0, com.powerbank.dto.AdminAccountRequestCreate p1);
    com.powerbank.dto.AdminAccountRequestRow approveAccountRequest(org.springframework.security.core.Authentication p0, java.lang.Long p1, com.powerbank.dto.ReviewRequest p2);
    com.powerbank.dto.AdminAccountRequestRow rejectAccountRequest(org.springframework.security.core.Authentication p0, java.lang.Long p1, com.powerbank.dto.ReviewRequest p2);
}
