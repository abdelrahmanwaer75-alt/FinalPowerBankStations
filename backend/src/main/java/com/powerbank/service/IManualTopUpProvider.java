package com.powerbank.service;

/** Behaviour of {@link ManualTopUpProvider}, so collaborators depend on the contract and not the class. */
public interface IManualTopUpProvider {

    java.lang.String describe();
    java.util.List<java.lang.String> methods();
    boolean requiresApproval();
    void onRequested(com.powerbank.service.WalletService.TopUp p0);
}
