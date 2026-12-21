package com.powerbank.feature.wallet.domain;

import java.util.List;

/**
 * How a top-up is paid for. The owner settled on a request an administrator
 * approves, which is {@link ManualTopUpProvider}. Keeping the decision behind
 * this interface means a card or a transfer can be added later without touching
 * the balance, the ledger or the rental flow.
 */
public interface TopUpProvider {

    /** Shown to the customer, so they know what happens after they submit. */
    String describe();

    /** The payment methods this provider accepts. */
    List<String> methods();

    /** True when a human must approve before the money lands. */
    boolean requiresApproval();

    /**
     * Called when a request is created. A provider that takes the money itself
     * would start the payment here; the manual one waits for approval.
     */
    void onRequested(WalletService.TopUp request);
}
