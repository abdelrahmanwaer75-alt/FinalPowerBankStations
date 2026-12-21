package com.powerbank.feature.pricing.data;

import com.powerbank.feature.pricing.data.PricingPlan;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PricingPlanRepository extends JpaRepository<PricingPlan, Integer> {
    Optional<PricingPlan> findFirstByActiveTrueOrderByIdDesc();
}
