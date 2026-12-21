package com.powerbank.feature.station.presentation;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record AddPowerBanksRequest(@Min(1) @Max(50) int count) {}
