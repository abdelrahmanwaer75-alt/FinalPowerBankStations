package com.powerbank.service;

/** Behaviour of {@link RentalCountdownNotices}, so collaborators depend on the contract and not the class. */
public interface IRentalCountdownNotices {

    void warnBeforeTimeRunsOut();
}
