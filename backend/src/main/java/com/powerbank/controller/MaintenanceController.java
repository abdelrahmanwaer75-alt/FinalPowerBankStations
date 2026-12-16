package com.powerbank.controller;

import com.powerbank.admin.AdminAccess;
import com.powerbank.admin.AuditService;
import com.powerbank.admin.MaintenanceService;
import com.powerbank.dto.*;
import com.powerbank.security.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/maintenance")
public class MaintenanceController {
    private final AdminAccess access; private final MaintenanceService maintenance; private final AuditService audit;
    public MaintenanceController(AdminAccess access,MaintenanceService maintenance,AuditService audit){this.access=access;this.maintenance=maintenance;this.audit=audit;}
    @GetMapping
    PageResponse<MaintenanceResponse> list(Authentication auth,@RequestParam(required=false) String status,
            @RequestParam(required=false) String q,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="25") int size){
        access.requireStaff(CurrentUser.id(auth));return maintenance.list(status,q,page,size);
    }
    @PostMapping
    ResponseEntity<MaintenanceResponse> create(Authentication auth,@Valid @RequestBody MaintenanceCreateRequest request){
        long actor=CurrentUser.id(auth);access.requireStaff(actor);var row=maintenance.create(actor,request);
        audit.success(actor,"MAINTENANCE_CREATED","maintenance_request",row.id(),null);
        return ResponseEntity.status(HttpStatus.CREATED).body(row);
    }
    @PutMapping("/{id}")
    MaintenanceResponse update(Authentication auth,@PathVariable Long id,@Valid @RequestBody MaintenanceUpdateRequest request){
        long actor=CurrentUser.id(auth);access.requireStaff(actor);var row=maintenance.update(id,actor,request);
        audit.success(actor,"MAINTENANCE_UPDATED","maintenance_request",id,"{\"status\":\""+(request.status()==null?"":request.status())+"\"}");return row;
    }
}
