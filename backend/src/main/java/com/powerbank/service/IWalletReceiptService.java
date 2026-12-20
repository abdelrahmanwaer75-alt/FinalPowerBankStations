package com.powerbank.service;

/** Behaviour of {@link WalletReceiptService}, so collaborators depend on the contract and not the class. */
public interface IWalletReceiptService {

    void save(long p0, long p1, org.springframework.web.multipart.MultipartFile p2);
    com.powerbank.service.WalletReceiptService.Stored read(long p0);
}
