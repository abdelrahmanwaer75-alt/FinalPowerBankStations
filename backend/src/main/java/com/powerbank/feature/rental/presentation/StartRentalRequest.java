package com.powerbank.feature.rental.presentation;

import jakarta.validation.constraints.NotNull;

/** The hours the customer is buying are chosen here, at pickup. */
public record StartRentalRequest(@NotNull Long reservationId, Integer hours) {}
