package com.powerbank.feature.station.presentation;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

public record StationUpsertRequest(
        @NotBlank @Size(max = 120) String name,
        @NotBlank @Size(max = 255) String address,
        @NotBlank @Size(max = 100) String city,
        @NotNull @DecimalMin("-90") @DecimalMax("90") BigDecimal latitude,
        @NotNull @DecimalMin("-180") @DecimalMax("180") BigDecimal longitude,
        @Min(1) @Max(500) int totalCapacity,
        @Size(max = 120) String openingHours,
        @Size(max = 20) String contactPhone,
        @Size(max = 2000) String description,
        @NotNull String status,
        @Size(max = 120) String nameAr,
        @Size(max = 120) String nameEn,
        @Size(max = 255) String addressAr,
        @Size(max = 255) String addressEn,
        @Size(max = 100) String cityAr,
        @Size(max = 100) String cityEn,
        @Size(max = 2000) String descriptionAr,
        @Size(max = 2000) String descriptionEn
) {}
