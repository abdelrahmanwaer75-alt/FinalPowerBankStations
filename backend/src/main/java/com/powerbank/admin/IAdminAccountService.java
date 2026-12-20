package com.powerbank.admin;

/** Behaviour of {@link AdminAccountService}, so collaborators depend on the contract and not the class. */
public interface IAdminAccountService {

    com.powerbank.dto.AdminAccountRequestsResponse list(long p0);
    com.powerbank.dto.AdminAccountRequestRow createPublicRequest(com.powerbank.dto.AdminAccountRequestCreate p0);
    com.powerbank.dto.AdminAccountRequestRow create(long p0, com.powerbank.dto.AdminAccountRequestCreate p1);
    com.powerbank.dto.AdminAccountRequestRow approve(long p0, long p1, java.lang.String p2);
    com.powerbank.dto.AdminAccountRequestRow reject(long p0, long p1, java.lang.String p2);
}
