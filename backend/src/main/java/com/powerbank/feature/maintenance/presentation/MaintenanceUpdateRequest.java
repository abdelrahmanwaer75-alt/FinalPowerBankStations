package com.powerbank.feature.maintenance.presentation;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
public record MaintenanceUpdateRequest(
        @Pattern(regexp="OPEN|ASSIGNED|IN_PROGRESS|COMPLETED|CANCELLED") String status,
        Long assignedTo, @Size(max=2000) String note) {}
