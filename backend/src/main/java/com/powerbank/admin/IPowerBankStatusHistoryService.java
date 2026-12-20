package com.powerbank.admin;

/** Behaviour of {@link PowerBankStatusHistoryService}, so collaborators depend on the contract and not the class. */
public interface IPowerBankStatusHistoryService {

    java.util.List<com.powerbank.dto.PowerBankStatusEventResponse> list(java.lang.Long p0);
}
