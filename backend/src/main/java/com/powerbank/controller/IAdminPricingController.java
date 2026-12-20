package com.powerbank.controller;

/** Behaviour of {@link AdminPricingController}, so collaborators depend on the contract and not the class. */
public interface IAdminPricingController {

    java.util.List<com.powerbank.dto.PricingResponse> plans(org.springframework.security.core.Authentication p0);
    org.springframework.http.ResponseEntity<com.powerbank.dto.PricingResponse> createPlan(org.springframework.security.core.Authentication p0, com.powerbank.dto.PricingUpsertRequest p1);
    com.powerbank.dto.PricingResponse updatePlan(org.springframework.security.core.Authentication p0, java.lang.Integer p1, com.powerbank.dto.PricingUpsertRequest p2);
    org.springframework.http.ResponseEntity<java.lang.Void> deletePlan(org.springframework.security.core.Authentication p0, java.lang.Integer p1);
    com.powerbank.dto.PricingResponse activatePlan(org.springframework.security.core.Authentication p0, java.lang.Integer p1);
}
