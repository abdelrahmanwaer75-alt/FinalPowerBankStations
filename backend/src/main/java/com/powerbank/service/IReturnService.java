package com.powerbank.service;

/** Behaviour of {@link ReturnService}, so collaborators depend on the contract and not the class. */
public interface IReturnService {

    com.powerbank.dto.ReturnResponse create(long p0, long p1, long p2);
    com.powerbank.dto.ReturnResponse get(long p0, long p1);
    java.lang.String status(long p0, long p1);
    com.powerbank.entity.RentalReturn owned(long p0, long p1);
    com.powerbank.entity.RentalReturn ownedForStaff(long p0);
}
