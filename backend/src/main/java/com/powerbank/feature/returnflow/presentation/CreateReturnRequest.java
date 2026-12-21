package com.powerbank.feature.returnflow.presentation;

import jakarta.validation.constraints.NotNull;

public record CreateReturnRequest(@NotNull Long rentalId, @NotNull Long returnStationId) {}
