package com.powerbank.controller;
import com.powerbank.admin.IAdminAccess;
import com.powerbank.admin.IAuditService;
import com.powerbank.service.IComplaintService;
import com.powerbank.admin.IMaintenanceService;

import com.powerbank.admin.AdminAccess;
import com.powerbank.admin.AuditService;
import com.powerbank.admin.MaintenanceService;
import com.powerbank.dto.*;
import com.powerbank.security.CurrentUser;
import com.powerbank.service.ComplaintService;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/maintenance")
public class MaintenanceController {
    private final IAdminAccess access; private final IMaintenanceService maintenance; private final IAuditService audit;
    private final IComplaintService complaints;
    public MaintenanceController(IAdminAccess access,IMaintenanceService maintenance,IAuditService audit,IComplaintService complaints){
        this.access=access;this.maintenance=maintenance;this.audit=audit;this.complaints=complaints;}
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
    /** Photos attached by a customer complaint; the staff viewer reads them one by one. */
    @GetMapping("/{id}/images")
    java.util.List<ImageResponse> images(Authentication auth,@PathVariable Long id){
        access.requireStaff(CurrentUser.id(auth));return complaints.listImages(id);
    }
    @GetMapping("/{id}/images/{imageId}")
    ResponseEntity<byte[]> image(Authentication auth,@PathVariable Long id,@PathVariable Long imageId){
        access.requireStaff(CurrentUser.id(auth));
        var stored=complaints.readImage(id,imageId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(stored.mimeType()))
                .header(HttpHeaders.CONTENT_DISPOSITION,"inline; filename=\""+stored.originalName()+"\"")
                .body(stored.content());
    }
    @PutMapping("/{id}")
    MaintenanceResponse update(Authentication auth,@PathVariable Long id,@Valid @RequestBody MaintenanceUpdateRequest request){
        long actor=CurrentUser.id(auth);access.requireStaff(actor);var row=maintenance.update(id,actor,request);
        audit.success(actor,"MAINTENANCE_UPDATED","maintenance_request",id,"{\"status\":\""+(request.status()==null?"":request.status())+"\"}");return row;
    }
}
