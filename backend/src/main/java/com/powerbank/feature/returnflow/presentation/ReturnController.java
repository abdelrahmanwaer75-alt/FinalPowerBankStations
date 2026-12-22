package com.powerbank.feature.returnflow.presentation;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.powerbank.feature.returnflow.presentation.CreateReturnRequest;
import com.powerbank.feature.returnflow.presentation.ImageResponse;
import com.powerbank.feature.returnflow.presentation.ReturnResponse;
import com.powerbank.security.CurrentUser;
import com.powerbank.feature.returnflow.domain.ReturnImageService;
import com.powerbank.feature.returnflow.domain.ReturnService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/returns")
public class ReturnController {

    private final ReturnService returns;
    private final ReturnImageService images;

    public ReturnController(ReturnService returns, ReturnImageService images) {
        this.returns = returns;
        this.images = images;
    }

    @PostMapping
    ResponseEntity<ReturnResponse> create(Authentication auth, @Valid @RequestBody CreateReturnRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(returns.create(CurrentUser.id(auth), req.rentalId(), req.returnStationId()));
    }

    @GetMapping("/{id}")
    ReturnResponse get(Authentication auth, @PathVariable Long id) {
        return returns.get(CurrentUser.id(auth), id);
    }

    @GetMapping("/{id}/status")
    Map<String, String> status(Authentication auth, @PathVariable Long id) {
        return Map.of("status", returns.status(CurrentUser.id(auth), id));
    }

    @PostMapping(value = "/{id}/images", consumes = "multipart/form-data")
    ResponseEntity<List<ImageResponse>> upload(Authentication auth, @PathVariable Long id,
                                               @RequestParam("files") List<MultipartFile> files,
                                               @RequestParam(required = false) String crackPercent,
                                               @RequestParam(required = false) String crackRegions) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(images.upload(CurrentUser.id(auth), id, files,
                        number(crackPercent), integer(crackRegions)));
    }

    private static Integer integer(String raw) {
        Double value = number(raw);
        return value == null ? null : (int) Math.round(value);
    }

    private static Double number(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return Double.parseDouble(raw.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
