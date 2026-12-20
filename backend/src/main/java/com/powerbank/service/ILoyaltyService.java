package com.powerbank.service;

/** Behaviour of {@link LoyaltyService}, so collaborators depend on the contract and not the class. */
public interface ILoyaltyService {

    java.lang.String referralCode(long p0);
    void applyReferral(long p0, java.lang.String p1);
    void awardForCompletedRental(com.powerbank.entity.Rental p0);
    long balance(long p0);
    java.util.Map<java.lang.String, java.lang.Object> summary(long p0);
    java.lang.String referralCodeReadOnly(long p0);
}
