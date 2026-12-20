package com.powerbank.controller;

import com.powerbank.admin.IAdminAccess;
import com.powerbank.admin.IAdminAccountService;
import com.powerbank.admin.IAdminStationService;
import com.powerbank.admin.IAuditService;
import com.powerbank.admin.IPowerBankStatusHistoryService;
import com.powerbank.admin.IPricingAdminService;
import com.powerbank.admin.IReturnReviewService;
import com.powerbank.admin.ReportsService;
import com.powerbank.dto.*;
import com.powerbank.entity.ReturnStatus;
import com.powerbank.service.IReturnImageService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import jakarta.validation.Valid;
import java.util.List;

/** Staff endpoints: the pricing plans. Each method checks the caller's role, then records the action. */
@RestController
@RequestMapping("/api/admin")
public class AdminPricingController implements IAdminPricingController {

    private final IStaffGuard guard;
    private final IPricingAdminService pricing;
    private final IAuditService audit;


    public AdminPricingController(IStaffGuard guard, IPricingAdminService pricing, IAuditService audit) {
        this.guard = guard;
        this.pricing = pricing;
        this.audit = audit;
    }

    @GetMapping("/pricing")
    public List<PricingResponse> plans(Authentication auth) {
        guard.staff(auth);
        return pricing.list();
    }
    @PostMapping("/pricing")
    public ResponseEntity<PricingResponse> createPlan(Authentication auth, @Valid @RequestBody PricingUpsertRequest req) {
        long actor = guard.staff(auth);
        PricingResponse created = pricing.create(req);
        audit.success(actor, "PRICING_CREATED", "pricing_plan", req.name(), null);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }
    @PutMapping("/pricing/{id}")
    public PricingResponse updatePlan(Authentication auth, @PathVariable Integer id,
                               @Valid @RequestBody PricingUpsertRequest req) {
        long actor = guard.staff(auth);
        PricingResponse updated = pricing.update(id, req);
        audit.success(actor, "PRICING_UPDATED", "pricing_plan", id, null);
        return updated;
    }
    @DeleteMapping("/pricing/{id}")
    public ResponseEntity<Void> deletePlan(Authentication auth, @PathVariable Integer id) {
        long actor = guard.staff(auth);
        pricing.delete(id);
        audit.success(actor, "PRICING_DELETED", "pricing_plan", id, null);
        return ResponseEntity.noContent().build();
    }
    @PostMapping("/pricing/{id}/activate")
    public PricingResponse activatePlan(Authentication auth, @PathVariable Integer id) {
        long actor = guard.staff(auth);
        PricingResponse active = pricing.activate(id);
        audit.success(actor, "PRICING_ACTIVATED", "pricing_plan", id, null);
        return active;
    }
}
