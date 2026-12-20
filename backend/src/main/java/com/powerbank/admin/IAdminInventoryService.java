package com.powerbank.admin;

/** Behaviour of {@link AdminInventoryService}, so collaborators depend on the contract and not the class. */
public interface IAdminInventoryService {

    java.util.List<com.powerbank.dto.PowerBankRow> powerBanks();
}
