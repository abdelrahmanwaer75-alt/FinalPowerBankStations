package com.powerbank.service;

/** Behaviour of {@link ReservationService}, so collaborators depend on the contract and not the class. */
public interface IReservationService {

    com.powerbank.dto.ReservationResponse create(long p0, long p1, int p2);
    java.util.List<com.powerbank.dto.ReservationResponse> activeHolds(long p0);
    com.powerbank.dto.ReservationResponse get(long p0, long p1);
    com.powerbank.dto.ReservationResponse cancel(long p0, long p1);
    void expireAllDue();
}
