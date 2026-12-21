package com.powerbank.feature.station.presentation;

import java.math.BigDecimal;

public record StationResponse(
        Long id,
        String name,
        String address,
        String city,
        BigDecimal latitude,
        BigDecimal longitude,
        int totalCapacity,
        long availableCount,
        String status,
        String openingHours,
        String contactPhone,
        String description,
        int returnSlotsLeft,
        String nameAr,
        String nameEn,
        String addressAr,
        String addressEn,
        String cityAr,
        String cityEn,
        String descriptionAr,
        String descriptionEn
) {}
