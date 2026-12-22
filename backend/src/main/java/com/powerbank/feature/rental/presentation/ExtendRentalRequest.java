package com.powerbank.feature.rental.presentation;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** The extra hours a customer buys on a rental that is already running. */
public record ExtendRentalRequest(@NotNull @Min(1) Integer hours) {}
