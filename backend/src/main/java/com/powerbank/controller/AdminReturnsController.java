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

/** Staff endpoints: the return photos and the decision on each return. Each method checks the caller's role, then records the action. */
@RestController
@RequestMapping("/api/admin")
public class AdminReturnsController implements IAdminReturnsController {

    private final IStaffGuard guard;
    private final IReturnReviewService reviews;
    private final IAuditService audit;
    private final IReturnImageService returnImages;


    public AdminReturnsController(IStaffGuard guard, IReturnReviewService reviews, IAuditService audit, IReturnImageService returnImages) {
        this.guard = guard;
        this.reviews = reviews;
        this.audit = audit;
        this.returnImages = returnImages;
    }

    @GetMapping("/returns")
    public List<AdminReturnRow> returnQueue(Authentication auth,
                                     @RequestParam(defaultValue = "PENDING_REVIEW") ReturnStatus status) {
        guard.staff(auth);
        return reviews.queue(status);
    }
    @GetMapping("/returns/{id}/images/{imageId}")
    public ResponseEntity<byte[]> returnPhoto(Authentication auth, @PathVariable Long id, @PathVariable Long imageId) {
        guard.staff(auth);
        var image = returnImages.readForStaff(id, imageId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"photo\"")
                .contentType(MediaType.parseMediaType(image.mimeType()))
                .body(image.content());
    }
    @PostMapping("/returns/{id}/approve")
    public ResponseEntity<Void> approve(Authentication auth, @PathVariable Long id,
                                 @Valid @RequestBody(required = false) ReviewRequest req) {
        long actor = guard.staff(auth);
        reviews.approve(actor, id, req == null ? null : req.notes());
        audit.success(actor, "RETURN_APPROVED", "return", id, null);
        return ResponseEntity.noContent().build();
    }
    @PostMapping("/returns/{id}/reject")
    public ResponseEntity<Void> reject(Authentication auth, @PathVariable Long id, @Valid @RequestBody ReviewRequest req) {
        long actor = guard.staff(auth);
        reviews.reject(actor, id, req.notes());
        audit.success(actor, "RETURN_REJECTED", "return", id, "{\"reason\":\"" + safe(req.notes()) + "\"}");
        return ResponseEntity.noContent().build();
    }
    @PostMapping("/returns/{id}/manual-review")
    public ResponseEntity<Void> manualReview(Authentication auth, @PathVariable Long id,
                                      @Valid @RequestBody(required = false) ReviewRequest req) {
        long actor = guard.staff(auth);
        reviews.requestManualReview(actor, id, req == null ? null : req.notes());
        audit.success(actor, "RETURN_MANUAL_REVIEW", "return", id, null);
        return ResponseEntity.noContent().build();
    }

    /** Escapes a note so it can sit inside the audit JSON without breaking it. */
    private static String safe(String text) {
        return text == null ? "" : text.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
