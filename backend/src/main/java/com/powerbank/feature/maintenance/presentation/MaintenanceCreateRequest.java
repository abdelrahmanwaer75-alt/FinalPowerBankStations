package com.powerbank.feature.maintenance.presentation;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
public record MaintenanceCreateRequest(Long stationId, Long powerBankId,
        @NotBlank @Size(max=4000) String issueDescription,
        @Pattern(regexp="LOW|MEDIUM|HIGH") String priority, @Size(max=2000) String note) {}
