package com.powerbank.service;

import java.math.BigDecimal;
import java.util.List;

/** The balance and every movement on it. */
public interface IWalletLedger {

    void ensureAccount(long userId);

    BigDecimal balance(long userId);

    BigDecimal giftBalance(long userId);

    BigDecimal totalBalance(long userId);

    BigDecimal creditGiftForPoints(long userId, int points, String reason);

    BigDecimal debit(long userId, BigDecimal amount, String kind, Long rentalId, Long reservationId,
                     Long topUpId, String note, Long createdBy);

    BigDecimal credit(long userId, BigDecimal amount, String kind, Long rentalId, Long reservationId,
                      Long topUpId, String note, Long createdBy);

    List<WalletService.Entry> entries(long userId, int limit);
}
