package com.powerbank.service;

/** Behaviour of {@link RentalService}, so collaborators depend on the contract and not the class. */
public interface IRentalService {

    com.powerbank.dto.RentalResponse start(long p0, long p1, java.lang.Integer p2);
    java.util.List<com.powerbank.dto.RentalResponse> active(long p0);
    java.util.List<com.powerbank.dto.RentalResponse> history(long p0);
    com.powerbank.dto.RentalResponse get(long p0, long p1);
}
