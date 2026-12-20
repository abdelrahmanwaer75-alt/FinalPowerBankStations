package com.powerbank.service;

/** Behaviour of {@link WaitingListService}, so collaborators depend on the contract and not the class. */
public interface IWaitingListService {

    com.powerbank.dto.WaitingListResponse join(long p0, long p1);
    java.util.List<com.powerbank.dto.WaitingListResponse> mine(long p0);
    com.powerbank.dto.WaitingListResponse leave(long p0, long p1);
    void promoteForAvailableStock(long p0, int p1);
    void reconcileAvailableStock(long p0);
    void fulfill(long p0, long p1);
}
