package com.powerbank.feature.pricing.presentation;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.powerbank.feature.pricing.presentation.PricingResponse;
import com.powerbank.feature.pricing.data.PricingPlan;
import com.powerbank.exception.ApiException;
import com.powerbank.feature.pricing.data.PricingPlanRepository;
import com.powerbank.feature.wallet.domain.WalletSettings;

/** Public: the rental price shown to customers before they reserve. */
@RestController
@RequestMapping("/api/pricing")
public class PricingController {

    private final PricingPlanRepository plans;
    private final WalletSettings settings;

    public PricingController(PricingPlanRepository plans, WalletSettings settings) {
        this.plans = plans;
        this.settings = settings;
    }

    @GetMapping("/active")
    PricingResponse active() {
        PricingPlan p = plans.findFirstByActiveTrueOrderByIdDesc()
                .orElseThrow(() -> new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "NO_PRICING_PLAN",
                        "No pricing plan is active"));
        WalletSettings.Settings money = settings.current();
        return new PricingResponse(p.getId(), p.getName(), p.getBaseFee(), p.getPricePerMinute(), p.getDailyMaxFee(),
                p.getFreeMinutes(), p.getLateFee(), p.getReservationFee(), p.isActive(),
                money.hourlyPrice(), money.reserveFee(), money.lateFeePerHour(),
                money.earlyReturnFeePercent(), money.cancelGraceMinutes(), money.cancelFee(),
                settings.enabled());
    }
}
