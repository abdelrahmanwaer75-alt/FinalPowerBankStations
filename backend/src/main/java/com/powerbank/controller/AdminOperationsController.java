package com.powerbank.controller;
import com.powerbank.admin.IAdminAccess;
import com.powerbank.admin.IAdminInventoryService;
import com.powerbank.admin.IAdminStaffService;
import com.powerbank.admin.IAuditQueryService;
import com.powerbank.admin.IAuditService;
import com.powerbank.admin.IReportsService;
import com.powerbank.admin.ISettingsService;

import com.powerbank.admin.*;
import com.powerbank.dto.AuditLogResponse;
import com.powerbank.dto.PageResponse;
import com.powerbank.security.CurrentUser;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
public class AdminOperationsController {
    private final IAdminAccess access;
    private final IAuditQueryService auditQuery;
    private final IReportsService reports;
    private final ISettingsService settings;
    private final IAuditService audit;
    private final IAdminInventoryService inventory;
    private final IAdminStaffService staff;
    public AdminOperationsController(IAdminAccess access, IAuditQueryService auditQuery,
            IReportsService reports, ISettingsService settings, IAuditService audit, IAdminInventoryService inventory, IAdminStaffService staff) {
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
    java.util.List<com.powerbank.dto.PowerBankRow> powerBanks(Authentication auth) {
        access.requireStaff(CurrentUser.id(auth)); return inventory.powerBanks();
    }
    @GetMapping("/staff")
    java.util.List<com.powerbank.dto.StaffOption> staff(Authentication auth) {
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
