package com.powerbank.feature.admin.presentation;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.powerbank.feature.admin.domain.AdminAccess;
import com.powerbank.feature.admin.domain.AdminAccountService;
import com.powerbank.feature.admin.domain.AdminStationService;
import com.powerbank.feature.admin.domain.AuditService;
import com.powerbank.feature.admin.domain.PowerBankStatusHistoryService;
import com.powerbank.feature.admin.domain.PricingAdminService;
import com.powerbank.feature.admin.domain.ReturnReviewService;
import com.powerbank.feature.station.presentation.AddPowerBanksRequest;
import com.powerbank.feature.admin.presentation.AdminAccountRequestCreate;
import com.powerbank.feature.admin.presentation.AdminAccountRequestRow;
import com.powerbank.feature.admin.presentation.AdminAccountRequestsResponse;
import com.powerbank.feature.admin.presentation.AdminReturnRow;
import com.powerbank.feature.station.presentation.PowerBankStatusEventResponse;
import com.powerbank.feature.pricing.presentation.PricingResponse;
import com.powerbank.feature.pricing.presentation.PricingUpsertRequest;
import com.powerbank.feature.admin.presentation.ReviewRequest;
import com.powerbank.feature.station.presentation.StationResponse;
import com.powerbank.feature.station.presentation.StationUpsertRequest;
import com.powerbank.feature.returnflow.data.ReturnStatus;
import com.powerbank.security.CurrentUser;

import jakarta.validation.Valid;

/** Staff endpoints. Each method checks the caller's role on the server, then records the action in audit_logs. */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AdminAccess access;
    private final ReturnReviewService reviews;
    private final AdminStationService stations;
    private final PricingAdminService pricing;
    private final AuditService audit;
    private final AdminAccountService adminAccounts;
    private final PowerBankStatusHistoryService statusHistory;
    private final com.powerbank.feature.returnflow.domain.ReturnImageService returnImages;
    private final com.powerbank.feature.admin.domain.ReportsService reports;

    public AdminController(AdminAccess access, ReturnReviewService reviews, AdminStationService stations,
                           PricingAdminService pricing, AuditService audit, AdminAccountService adminAccounts,
                           PowerBankStatusHistoryService statusHistory,
                           com.powerbank.feature.returnflow.domain.ReturnImageService returnImages,
                           com.powerbank.feature.admin.domain.ReportsService reports) {
        this.access = access;
        this.reviews = reviews;
        this.stations = stations;
        this.pricing = pricing;
        this.audit = audit;
        this.adminAccounts = adminAccounts;
        this.statusHistory = statusHistory;
        this.returnImages = returnImages;
        this.reports = reports;
    }

    private long staff(Authentication auth) {
        long id = CurrentUser.id(auth);
        access.requireStaff(id);
        return id;
    }

    private long superAdmin(Authentication auth) {
        long id = CurrentUser.id(auth);
        access.requireSuperAdmin(id);
        return id;
    }

    /* ---- staff account requests ---- */

    @GetMapping("/account-requests")
    AdminAccountRequestsResponse accountRequests(Authentication auth) {
        return adminAccounts.list(staff(auth));
    }

    @PostMapping("/account-requests")
    ResponseEntity<AdminAccountRequestRow> createAccountRequest(Authentication auth,
            @Valid @RequestBody AdminAccountRequestCreate request) {
        long actor = staff(auth);
        AdminAccountRequestRow created = adminAccounts.create(actor, request);
        audit.success(actor, "STAFF_ACCOUNT_REQUESTED", "admin_account_request", created.id(), null);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PostMapping("/account-requests/{id}/approve")
    AdminAccountRequestRow approveAccountRequest(Authentication auth, @PathVariable Long id,
            @Valid @RequestBody(required = false) ReviewRequest request) {
        long actor = superAdmin(auth);
        AdminAccountRequestRow approved = adminAccounts.approve(id, actor, request == null ? null : request.notes());
        audit.success(actor, "STAFF_ACCOUNT_APPROVED", "admin_account_request", id, null);
        return approved;
    }

    @PostMapping("/account-requests/{id}/reject")
    AdminAccountRequestRow rejectAccountRequest(Authentication auth, @PathVariable Long id,
            @Valid @RequestBody(required = false) ReviewRequest request) {
        long actor = superAdmin(auth);
        AdminAccountRequestRow rejected = adminAccounts.reject(id, actor, request == null ? null : request.notes());
        audit.success(actor, "STAFF_ACCOUNT_REJECTED", "admin_account_request", id, null);
        return rejected;
    }

    /* ---- returns ---- */

    @GetMapping("/returns")
    List<AdminReturnRow> returnQueue(Authentication auth,
                                     @RequestParam(required = false) ReturnStatus status) {
        staff(auth);
        return reviews.queue(status);
    }

    @GetMapping("/returns/{id}/images/{imageId}")
    ResponseEntity<byte[]> returnPhoto(Authentication auth, @PathVariable Long id, @PathVariable Long imageId) {
        staff(auth);
        var image = returnImages.readForStaff(id, imageId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"photo\"")
                .contentType(MediaType.parseMediaType(image.mimeType()))
                .body(image.content());
    }

    @PostMapping("/returns/{id}/approve")
    ResponseEntity<Void> approve(Authentication auth, @PathVariable Long id,
                                 @Valid @RequestBody(required = false) ReviewRequest req) {
        long actor = staff(auth);
        reviews.approve(actor, id, req == null ? null : req.notes());
        audit.success(actor, "RETURN_APPROVED", "return", id, null);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/returns/{id}/reject")
    ResponseEntity<Void> reject(Authentication auth, @PathVariable Long id,
                                @Valid @RequestBody RejectReturnRequest req) {
        long actor = staff(auth);
        reviews.reject(actor, id, req.notes(), req.amount());
        audit.success(actor, "RETURN_REJECTED", "return", id,
                "{\"reason\":\"" + safe(req.notes()) + "\",\"amount\":\""
                        + (req.amount() == null ? "0" : req.amount().toPlainString()) + "\"}");
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/returns/{id}/manual-review")
    ResponseEntity<Void> manualReview(Authentication auth, @PathVariable Long id,
                                      @Valid @RequestBody(required = false) ReviewRequest req) {
        long actor = staff(auth);
        reviews.requestManualReview(actor, id, req == null ? null : req.notes());
        audit.success(actor, "RETURN_MANUAL_REVIEW", "return", id, null);
        return ResponseEntity.noContent().build();
    }

    /* ---- stations and devices ---- */

    @GetMapping("/stations")
    List<StationResponse> allStations(Authentication auth) {
        staff(auth);
        return stations.all();
    }

    /**
     * The admin dashboard used to fetch the station list and two return queues separately.
     * One call returns both, so the page waits on one round trip instead of three.
     */
    @GetMapping("/overview")
    java.util.Map<String, Object> overview(Authentication auth) {
        staff(auth);
        java.util.List<com.powerbank.feature.station.presentation.StationResponse> all = stations.all();
        // A max-heap on the reversed comparator surfaces the stations with the fewest free units
        // first, which is what the dashboard wants to show: where the network is running dry.
        // A live station outranks a closed one, so a closed station with no units never heads
        // the list, and the heap owns the order so the page does not sort it again.
        datastructure.heap.PriorityHeap<com.powerbank.feature.station.presentation.StationResponse> attention =
                new datastructure.heap.PriorityHeap<>(
                        java.util.Comparator
                                .comparingInt((com.powerbank.feature.station.presentation.StationResponse station) ->
                                        "ACTIVE".equals(station.status()) ? 0 : 1)
                                .thenComparingLong(com.powerbank.feature.station.presentation.StationResponse::availableCount)
                                .reversed());
        for (com.powerbank.feature.station.presentation.StationResponse station : all) attention.insert(station);
        Object[] needAttention = attention.top(15);
        return java.util.Map.of(
                "stations", all,
                "summary", reports.summary(),
                "stationsNeedingAttention", java.util.Arrays.asList(needAttention));
    }

    @PostMapping("/stations")
    ResponseEntity<StationResponse> createStation(Authentication auth, @Valid @RequestBody StationUpsertRequest req) {
        long actor = staff(auth);
        StationResponse created = stations.create(req);
        audit.success(actor, "STATION_CREATED", "station", created.id(), null);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/stations/{id}")
    StationResponse updateStation(Authentication auth, @PathVariable Long id,
                                  @Valid @RequestBody StationUpsertRequest req) {
        long actor = staff(auth);
        StationResponse updated = stations.update(id, req);
        audit.success(actor, "STATION_UPDATED", "station", id, null);
        return updated;
    }

    /** Deletes a station and its units, or says what is still using it. */
    @DeleteMapping("/stations/{id}")
    AdminStationService.StationDeletion deleteStation(Authentication auth, @PathVariable Long id) {
        long actor = staff(auth);
        var result = stations.delete(id);
        audit.success(actor, "STATION_DELETED", "station", id, result.units() + " unit(s)");
        return result;
    }

    /** Deletes several at once, refusing each one that is still in use and saying why. */
    @PostMapping("/stations/bulk-delete")
    List<AdminStationService.StationDeletion> deleteStations(Authentication auth,
                                                             @RequestBody BulkDeleteRequest req) {
        long actor = staff(auth);
        List<AdminStationService.StationDeletion> results = stations.deleteAll(req.ids());
        long deleted = results.stream().filter(r -> r.skippedBecause() == null).count();
        audit.success(actor, "STATIONS_DELETED", "station", null,
                deleted + " deleted, " + (results.size() - deleted) + " skipped");
        return results;
    }

    public record BulkDeleteRequest(List<Long> ids) {}

    @PostMapping("/stations/{id}/powerbanks")
    StationResponse addPowerBanks(Authentication auth, @PathVariable Long id,
                                  @Valid @RequestBody AddPowerBanksRequest req) {
        long actor = staff(auth);
        StationResponse updated = stations.addPowerBanks(id, req);
        audit.success(actor, "POWERBANKS_ADDED", "station", id, "{\"count\":" + req.count() + "}");
        return updated;
    }

    @GetMapping("/powerbank-status-history")
    List<PowerBankStatusEventResponse> powerBankStatusHistory(Authentication auth,
            @RequestParam(required = false) Long powerBankId) {
        staff(auth);
        return statusHistory.list(powerBankId);
    }

    /* ---- pricing ---- */

    @GetMapping("/pricing")
    List<PricingResponse> plans(Authentication auth) {
        staff(auth);
        return pricing.list();
    }

    @PostMapping("/pricing")
    ResponseEntity<PricingResponse> createPlan(Authentication auth, @Valid @RequestBody PricingUpsertRequest req) {
        long actor = staff(auth);
        PricingResponse created = pricing.create(req);
        audit.success(actor, "PRICING_CREATED", "pricing_plan", req.name(), null);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/pricing/{id}")
    PricingResponse updatePlan(Authentication auth, @PathVariable Integer id,
                               @Valid @RequestBody PricingUpsertRequest req) {
        long actor = staff(auth);
        PricingResponse updated = pricing.update(id, req);
        audit.success(actor, "PRICING_UPDATED", "pricing_plan", id, null);
        return updated;
    }

    @DeleteMapping("/pricing/{id}")
    ResponseEntity<Void> deletePlan(Authentication auth, @PathVariable Integer id) {
        long actor = staff(auth);
        pricing.delete(id);
        audit.success(actor, "PRICING_DELETED", "pricing_plan", id, null);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/pricing/{id}/activate")
    PricingResponse activatePlan(Authentication auth, @PathVariable Integer id) {
        long actor = staff(auth);
        PricingResponse active = pricing.activate(id);
        audit.success(actor, "PRICING_ACTIVATED", "pricing_plan", id, null);
        return active;
    }

    private static String safe(String text) {
        return text == null ? "" : text.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
