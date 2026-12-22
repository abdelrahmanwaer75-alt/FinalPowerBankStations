package com.powerbank.feature.admin.presentation;

import com.powerbank.feature.admin.domain.*;
import com.powerbank.feature.admin.presentation.AuditLogResponse;
import com.powerbank.shared.web.PageResponse;
import com.powerbank.security.CurrentUser;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.util.Map;
import com.powerbank.feature.admin.domain.AdminAccess;
import com.powerbank.feature.admin.domain.AdminInventoryService;
import com.powerbank.feature.admin.domain.AdminStaffService;
import com.powerbank.feature.admin.domain.AuditQueryService;
import com.powerbank.feature.admin.domain.AuditService;
import com.powerbank.feature.admin.domain.ReportsService;
import com.powerbank.feature.admin.domain.SettingsService;

@RestController
@RequestMapping("/api/admin")
public class AdminOperationsController {
    private final AdminAccess access;
    private final AuditQueryService auditQuery;
    private final ReportsService reports;
    private final SettingsService settings;
    private final AuditService audit;
    private final AdminInventoryService inventory;
    private final AdminStaffService staff;
    public AdminOperationsController(AdminAccess access, AuditQueryService auditQuery,
            ReportsService reports, SettingsService settings, AuditService audit, AdminInventoryService inventory, AdminStaffService staff) {
        this.access=access; this.auditQuery=auditQuery; this.reports=reports; this.settings=settings; this.audit=audit; this.inventory=inventory; this.staff=staff;
    }
    @GetMapping("/audit")
    PageResponse<AuditLogResponse> audit(Authentication auth,
            @RequestParam(required=false) String actor,@RequestParam(required=false) String action,@RequestParam(required=false) String entityType,
            @RequestParam(required=false) String result,@RequestParam(defaultValue="0") int page,
            @RequestParam(defaultValue="25") int size) {
        access.requireStaff(CurrentUser.id(auth)); return auditQuery.list(actor,action,entityType,result,page,size);
    }
    @GetMapping("/reports/summary")
    Map<String,Object> reportSummary(Authentication auth) { access.requireStaff(CurrentUser.id(auth)); return reports.summary(); }
    @GetMapping("/reports/monthly")
    java.util.List<Map<String,Object>> monthly(Authentication auth,@RequestParam(defaultValue="12") int months) {
        access.requireStaff(CurrentUser.id(auth)); return reports.monthly(months);
    }
    @GetMapping("/reports/crack-stations")
    java.util.List<Map<String,Object>> crackStations(Authentication auth) { access.requireStaff(CurrentUser.id(auth)); return reports.crackByStation(); }
    @GetMapping("/reports/stations")
    java.util.List<Map<String,Object>> stationUsage(Authentication auth) { access.requireStaff(CurrentUser.id(auth)); return reports.stationUsage(); }
    @GetMapping("/settings")
    Map<String,String> settings(Authentication auth) { access.requireStaff(CurrentUser.id(auth)); return settings.read(); }
    @PutMapping("/settings")
    Map<String,String> updateSettings(Authentication auth,@RequestBody Map<String,String> values) {
        long actor=CurrentUser.id(auth);access.requireStaff(actor);
        Map<String,String> saved=settings.update(actor,values);
        audit.success(actor,"SETTINGS_UPDATED","system_settings",String.join(",",values.keySet()),null);
        return saved;
    }
    @GetMapping("/powerbanks")
    java.util.List<com.powerbank.feature.station.presentation.PowerBankRow> powerBanks(Authentication auth) {
        access.requireStaff(CurrentUser.id(auth)); return inventory.powerBanks();
    }
    @GetMapping("/staff")
    java.util.List<com.powerbank.feature.customer.presentation.StaffOption> staff(Authentication auth) {
        access.requireStaff(CurrentUser.id(auth)); return staff.list();
    }
    @DeleteMapping("/staff/{id}")
    org.springframework.http.ResponseEntity<Void> removeStaff(Authentication auth, @PathVariable long id) {
        long actor = CurrentUser.id(auth);
        access.requireSuperAdmin(actor);
        staff.remove(actor, id);
        return org.springframework.http.ResponseEntity.noContent().build();
    }
}
