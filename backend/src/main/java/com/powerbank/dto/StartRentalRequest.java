package com.powerbank.dto;

import jakarta.validation.constraints.NotNull;

/** The hours the customer is buying are chosen here, at pickup. */
public record StartRentalRequest(@NotNull Long reservationId, Integer hours) {}
