package com.powerbank.service;

import java.math.BigDecimal;

/** Charging what a rental owes and returning what the customer is owed. */
public interface IWalletSettlement {

    BigDecimal chargeUpTo(long userId, BigDecimal amount, String kind, Long rentalId, String note);

    BigDecimal outstanding(long userId);

    void refundReservationFee(long userId, long reservationId);
}
