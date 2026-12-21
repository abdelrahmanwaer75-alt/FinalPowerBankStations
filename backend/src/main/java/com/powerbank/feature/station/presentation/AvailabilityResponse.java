package com.powerbank.feature.station.presentation;

public record AvailabilityResponse(Long stationId, int totalCapacity, long available, long rented, long returnSlotsLeft) {}
