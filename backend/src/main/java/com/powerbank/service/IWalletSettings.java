package com.powerbank.service;

/** Behaviour of {@link WalletSettings}, so collaborators depend on the contract and not the class. */
public interface IWalletSettings {

    com.powerbank.service.WalletSettings.Settings current();
    com.powerbank.service.WalletSettings.Settings update(java.math.BigDecimal p0, java.math.BigDecimal p1, java.math.BigDecimal p2, java.lang.Integer p3, java.lang.Integer p4, java.lang.Integer p5, java.math.BigDecimal p6, java.math.BigDecimal p7, java.math.BigDecimal p8, java.math.BigDecimal p9);
    boolean enabled();
    void setEnabled(boolean p0);
    java.math.BigDecimal requiredToReserve();
}
