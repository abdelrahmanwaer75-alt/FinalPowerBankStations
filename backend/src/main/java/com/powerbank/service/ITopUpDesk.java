package com.powerbank.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** Top-up requests and the decision that moves the money. */
public interface ITopUpDesk {

    WalletService.TopUp requestTopUp(long userId, BigDecimal amount, String method, String reference, String note);

    List<WalletService.TopUp> topUpsOf(long userId);

    List<WalletService.TopUp> topUpsByStatus(String status);

    List<Map<String, Object>> recentTopUps(int limit);

    WalletService.TopUp topUpOf(long userId, long id);

    WalletService.TopUp topUp(long id);

    WalletService.TopUp decideTopUp(long adminId, long id, boolean approve, String adminNote);

    BigDecimal adjust(long adminId, long userId, BigDecimal amount, String note);

    BigDecimal outstanding(long userId);
}
