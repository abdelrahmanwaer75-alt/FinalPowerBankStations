package com.powerbank.feature.admin.domain;

import java.util.List;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.powerbank.feature.pricing.presentation.PricingResponse;
import com.powerbank.feature.pricing.presentation.PricingUpsertRequest;
import com.powerbank.feature.pricing.data.PricingPlan;
import com.powerbank.exception.ApiException;
import com.powerbank.feature.pricing.data.PricingPlanRepository;
import com.powerbank.feature.wallet.domain.WalletSettings;

/** Pricing plans. Old plans are kept, so past rentals still show the price they were charged. */
@Service
@Transactional
public class PricingAdminService {

    private final WalletSettings settings;

    private final PricingPlanRepository plans;

    public PricingAdminService(PricingPlanRepository plans, WalletSettings settings) {
        this.plans = plans;
        this.settings = settings;
    }

    @Transactional(readOnly = true)
    public List<PricingResponse> list() {
        return plans.findAll().stream().map(this::toResponse).toList();
    }

    public PricingResponse create(PricingUpsertRequest req) {
        if (req.dailyMaxFee() != null && req.dailyMaxFee().compareTo(req.pricePerMinute()) < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PRICING",
                    "The daily maximum cannot be lower than the price per minute");
        }
        PricingPlan plan = new PricingPlan(req.name().trim(), req.baseFee(), req.pricePerMinute(),
                req.dailyMaxFee(), req.freeMinutes(), req.lateFee(), req.reservationFee());
        plans.save(plan);
        return toResponse(plan);
    }

    /** Edits a plan in place. The id stays the same, so active plans can be corrected. */
    public PricingResponse update(int id, PricingUpsertRequest req) {
        if (req.dailyMaxFee() != null && req.dailyMaxFee().compareTo(req.pricePerMinute()) < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PRICING",
                    "The daily maximum cannot be lower than the price per minute");
        }
        PricingPlan plan = plans.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "PLAN_NOT_FOUND", "Pricing plan not found"));
        plan.apply(req.name().trim(), req.baseFee(), req.pricePerMinute(), req.dailyMaxFee(), req.freeMinutes(),
                req.lateFee(), req.reservationFee());
        return toResponse(plan);
    }

    /** Deletes a plan that nothing points at. The active plan has to be replaced first. */
    public void delete(int id) {
        PricingPlan plan = plans.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "PLAN_NOT_FOUND", "Pricing plan not found"));
        if (plan.isActive()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PLAN_ACTIVE",
                    "Activate another plan before deleting this one");
        }
        plans.delete(plan);
        try {
            plans.flush();
        } catch (DataIntegrityViolationException inUse) {
            throw new ApiException(HttpStatus.CONFLICT, "PLAN_IN_USE",
                    "A rental already uses this plan, so it has to stay");
        }
    }

    /** Makes one plan active and deactivates the rest, so exactly one plan is used for new rentals. */
    public PricingResponse activate(int id) {
        PricingPlan target = plans.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "PLAN_NOT_FOUND", "Pricing plan not found"));
        for (PricingPlan p : plans.findAll()) {
            p.setActive(p.getId().equals(id));
        }
        return toResponse(target);
    }

    private PricingResponse toResponse(PricingPlan p) {
        WalletSettings.Settings money = settings.current();
        return new PricingResponse(p.getId(), p.getName(), p.getBaseFee(), p.getPricePerMinute(), p.getDailyMaxFee(),
                p.getFreeMinutes(), p.getLateFee(), p.getReservationFee(), p.isActive(),
                money.hourlyPrice(), money.reserveFee(), money.lateFeePerHour(),
                money.earlyReturnFeePercent(), money.cancelGraceMinutes(), money.cancelFee(),
                settings.enabled());
    }
}
