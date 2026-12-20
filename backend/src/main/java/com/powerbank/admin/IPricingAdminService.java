package com.powerbank.admin;

/** Behaviour of {@link PricingAdminService}, so collaborators depend on the contract and not the class. */
public interface IPricingAdminService {

    java.util.List<com.powerbank.dto.PricingResponse> list();
    com.powerbank.dto.PricingResponse create(com.powerbank.dto.PricingUpsertRequest p0);
    com.powerbank.dto.PricingResponse update(int p0, com.powerbank.dto.PricingUpsertRequest p1);
    void delete(int p0);
    com.powerbank.dto.PricingResponse activate(int p0);
}
