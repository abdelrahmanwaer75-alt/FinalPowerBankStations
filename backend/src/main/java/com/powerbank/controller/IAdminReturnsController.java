package com.powerbank.controller;

/** Behaviour of {@link AdminReturnsController}, so collaborators depend on the contract and not the class. */
public interface IAdminReturnsController {

    java.util.List<com.powerbank.dto.AdminReturnRow> returnQueue(org.springframework.security.core.Authentication p0, com.powerbank.entity.ReturnStatus p1);
    org.springframework.http.ResponseEntity<byte[]> returnPhoto(org.springframework.security.core.Authentication p0, java.lang.Long p1, java.lang.Long p2);
    org.springframework.http.ResponseEntity<java.lang.Void> approve(org.springframework.security.core.Authentication p0, java.lang.Long p1, com.powerbank.dto.ReviewRequest p2);
    org.springframework.http.ResponseEntity<java.lang.Void> reject(org.springframework.security.core.Authentication p0, java.lang.Long p1, com.powerbank.dto.ReviewRequest p2);
    org.springframework.http.ResponseEntity<java.lang.Void> manualReview(org.springframework.security.core.Authentication p0, java.lang.Long p1, com.powerbank.dto.ReviewRequest p2);
}
