package com.powerbank.service;

/** Behaviour of {@link WalletService}, so collaborators depend on the contract and not the class. */
public interface IWalletService {

    java.math.BigDecimal balance(long p0);
    java.math.BigDecimal giftBalance(long p0);
    java.math.BigDecimal totalBalance(long p0);
    java.math.BigDecimal creditGiftForPoints(long p0, int p1, java.lang.String p2);
    java.math.BigDecimal debit(long p0, java.math.BigDecimal p1, java.lang.String p2, java.lang.Long p3, java.lang.Long p4, java.lang.Long p5, java.lang.String p6, java.lang.Long p7);
    java.math.BigDecimal credit(long p0, java.math.BigDecimal p1, java.lang.String p2, java.lang.Long p3, java.lang.Long p4, java.lang.Long p5, java.lang.String p6, java.lang.Long p7);
    java.util.List<com.powerbank.service.WalletService.Entry> entries(long p0, int p1);
    com.powerbank.service.WalletService.TopUp requestTopUp(long p0, java.math.BigDecimal p1, java.lang.String p2, java.lang.String p3, java.lang.String p4);
    java.util.List<com.powerbank.service.WalletService.TopUp> topUpsOf(long p0);
    java.util.List<com.powerbank.service.WalletService.TopUp> topUpsByStatus(java.lang.String p0);
    java.util.List<java.util.Map<java.lang.String, java.lang.Object>> recentTopUps(int p0);
    com.powerbank.service.WalletService.TopUp topUpOf(long p0, long p1);
    com.powerbank.service.WalletService.TopUp topUp(long p0);
    com.powerbank.service.WalletService.TopUp decideTopUp(long p0, long p1, boolean p2, java.lang.String p3);
    java.math.BigDecimal adjust(long p0, long p1, java.math.BigDecimal p2, java.lang.String p3);
    java.math.BigDecimal outstanding(long p0);
    java.math.BigDecimal chargeUpTo(long p0, java.math.BigDecimal p1, java.lang.String p2, java.lang.Long p3, java.lang.String p4);
    void refundReservationFee(long p0, long p1);
}
