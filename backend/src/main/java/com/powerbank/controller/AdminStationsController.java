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

/** Staff endpoints: stations, their units, the status history and the dashboard. Each method checks the caller's role, then records the action. */
@RestController
@RequestMapping("/api/admin")
public class AdminStationsController implements IAdminStationsController {

    private final IStaffGuard guard;
    private final IAdminStationService stations;
    private final IPowerBankStatusHistoryService statusHistory;
    private final IAuditService audit;
    private final ReportsService reports;


    public AdminStationsController(IStaffGuard guard, IAdminStationService stations, IPowerBankStatusHistoryService statusHistory, IAuditService audit, ReportsService reports) {
        this.guard = guard;
        this.stations = stations;
        this.statusHistory = statusHistory;
        this.audit = audit;
        this.reports = reports;
    }

    @GetMapping("/stations")
    public List<StationResponse> allStations(Authentication auth) {
        guard.staff(auth);
        return stations.all();
    }
    /**
     * The admin dashboard used to fetch the station list and two return queues separately.
     * One call returns both, so the page waits on one round trip instead of three.
     */
    @GetMapping("/overview")
    public java.util.Map<String, Object> overview(Authentication auth) {
        guard.staff(auth);
        java.util.List<com.powerbank.dto.StationResponse> all = stations.all();
        // A max-heap on the reversed comparator surfaces the stations with the fewest free units
        // first, which is what the dashboard wants to show: where the network is running dry.
        datastructure.heap.PriorityHeap<com.powerbank.dto.StationResponse> attention =
                new datastructure.heap.PriorityHeap<>(
                        java.util.Comparator.comparingLong(
                                com.powerbank.dto.StationResponse::availableCount).reversed());
        for (com.powerbank.dto.StationResponse station : all) attention.insert(station);
        Object[] needAttention = attention.top(3);
        return java.util.Map.of(
                "stations", all,
                "summary", reports.summary(),
                "stationsNeedingAttention", java.util.Arrays.asList(needAttention));
    }
    @PostMapping("/stations")
    public ResponseEntity<StationResponse> createStation(Authentication auth, @Valid @RequestBody StationUpsertRequest req) {
        long actor = guard.staff(auth);
        StationResponse created = stations.create(req);
        audit.success(actor, "STATION_CREATED", "station", created.id(), null);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }
    @PutMapping("/stations/{id}")
    public StationResponse updateStation(Authentication auth, @PathVariable Long id,
                                  @Valid @RequestBody StationUpsertRequest req) {
        long actor = guard.staff(auth);
        StationResponse updated = stations.update(id, req);
        audit.success(actor, "STATION_UPDATED", "station", id, null);
        return updated;
    }
    @PostMapping("/stations/{id}/powerbanks")
    public StationResponse addPowerBanks(Authentication auth, @PathVariable Long id,
                                  @Valid @RequestBody AddPowerBanksRequest req) {
        long actor = guard.staff(auth);
        StationResponse updated = stations.addPowerBanks(id, req);
        audit.success(actor, "POWERBANKS_ADDED", "station", id, "{\"count\":" + req.count() + "}");
        return updated;
    }
    @GetMapping("/powerbank-status-history")
    public List<PowerBankStatusEventResponse> powerBankStatusHistory(Authentication auth,
            @RequestParam(required = false) Long powerBankId) {
        guard.staff(auth);
        return statusHistory.list(powerBankId);
    }
}
