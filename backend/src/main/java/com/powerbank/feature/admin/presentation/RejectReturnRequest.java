package com.powerbank.feature.admin.presentation;

import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * A rejection carries the reason the customer reads and the damage amount the person who
 * decided it typed. The amount may be left out: then nothing beyond the time still owed is
 * taken, which is what a rejection without damage needs.
 */
public record RejectReturnRequest(@Size(max = 500) String notes, BigDecimal amount) {}
