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

/** Staff endpoints: what staff ask for and what the owner answers. Each method checks the caller's role, then records the action. */
@RestController
@RequestMapping("/api/admin")
public class AdminAccountRequestsController implements IAdminAccountRequestsController {

    private final IStaffGuard guard;
    private final IAdminAccountService adminAccounts;
    private final IAuditService audit;


    public AdminAccountRequestsController(IStaffGuard guard, IAdminAccountService adminAccounts, IAuditService audit) {
        this.guard = guard;
        this.adminAccounts = adminAccounts;
        this.audit = audit;
    }

    @GetMapping("/account-requests")
    public AdminAccountRequestsResponse accountRequests(Authentication auth) {
        return adminAccounts.list(guard.staff(auth));
    }
    @PostMapping("/account-requests")
    public ResponseEntity<AdminAccountRequestRow> createAccountRequest(Authentication auth,
            @Valid @RequestBody AdminAccountRequestCreate request) {
        long actor = guard.staff(auth);
        AdminAccountRequestRow created = adminAccounts.create(actor, request);
        audit.success(actor, "STAFF_ACCOUNT_REQUESTED", "admin_account_request", created.id(), null);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }
    @PostMapping("/account-requests/{id}/approve")
    public AdminAccountRequestRow approveAccountRequest(Authentication auth, @PathVariable Long id,
            @Valid @RequestBody(required = false) ReviewRequest request) {
        long actor = guard.superAdmin(auth);
        AdminAccountRequestRow approved = adminAccounts.approve(id, actor, request == null ? null : request.notes());
        audit.success(actor, "STAFF_ACCOUNT_APPROVED", "admin_account_request", id, null);
        return approved;
    }
    @PostMapping("/account-requests/{id}/reject")
    public AdminAccountRequestRow rejectAccountRequest(Authentication auth, @PathVariable Long id,
            @Valid @RequestBody(required = false) ReviewRequest request) {
        long actor = guard.superAdmin(auth);
        AdminAccountRequestRow rejected = adminAccounts.reject(id, actor, request == null ? null : request.notes());
        audit.success(actor, "STAFF_ACCOUNT_REJECTED", "admin_account_request", id, null);
        return rejected;
    }
}
