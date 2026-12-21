package com.powerbank.feature.wallet.domain;

import org.springframework.stereotype.Service;

import java.util.List;

/** The customer asks, an administrator approves, and the approval credits the wallet. */
@Service
public class ManualTopUpProvider implements TopUpProvider {

    @Override
    public String describe() {
        return "Send the amount, then wait for an administrator to approve it.";
    }

    @Override
    public List<String> methods() {
        return List.of("VODAFONE_CASH", "INSTAPAY", "CASH", "OTHER");
    }

    @Override
    public boolean requiresApproval() {
        return true;
    }

    @Override
    public void onRequested(WalletService.TopUp request) {
        // Nothing to do: the administrator's approval is what credits the wallet.
    }
}
