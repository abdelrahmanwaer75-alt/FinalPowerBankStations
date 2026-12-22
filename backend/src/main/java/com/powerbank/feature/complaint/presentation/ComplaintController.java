package com.powerbank.feature.complaint.presentation;

import com.powerbank.feature.complaint.presentation.ComplaintResponse;
import com.powerbank.feature.complaint.domain.ComplaintService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/** Public crack complaints: no sign-in needed, one ticket per photo. */
@RestController
@RequestMapping("/api/complaints")
public class ComplaintController {

    private final ComplaintService complaints;

    public ComplaintController(ComplaintService complaints) {
        this.complaints = complaints;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<ComplaintResponse> create(Authentication auth, HttpServletRequest http,
            @RequestParam(required = false) Long stationId,
            @RequestParam(required = false) String serial,
            @RequestParam(required = false) String reporterName,
            @RequestParam(required = false) String reporterPhone,
            @RequestParam(required = false) String note,
            @RequestParam(required = false) String method,
            @RequestParam(required = false) String crackPercent,
            @RequestParam(required = false) String objectCount,
            @RequestParam(required = false) String largestRegionPercent,
            @RequestParam(required = false) String pixels,
            @RequestParam(required = false) java.util.List<MultipartFile> photo,
            @RequestParam(required = false) java.util.List<MultipartFile> overlay) {
        Long userId = auth != null && auth.getPrincipal() instanceof Long id ? id : null;
        ComplaintService.Form form = new ComplaintService.Form(stationId, serial, reporterName, reporterPhone,
                note, method, number(crackPercent), (int) number(objectCount),
                number(largestRegionPercent), (long) number(pixels));
        var row = complaints.create(http.getRemoteAddr(), userId, form, photo, overlay);
        return ResponseEntity.status(HttpStatus.CREATED).body(row);
    }

    private static double number(String raw) {
        if (raw == null || raw.isBlank()) return 0d;
        try {
            return Double.parseDouble(raw.trim());
        } catch (NumberFormatException e) {
            return 0d;
        }
    }
}
