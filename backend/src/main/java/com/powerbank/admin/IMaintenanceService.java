package com.powerbank.admin;

/** Behaviour of {@link MaintenanceService}, so collaborators depend on the contract and not the class. */
public interface IMaintenanceService {

    com.powerbank.dto.PageResponse<com.powerbank.dto.MaintenanceResponse> list(java.lang.String p0, java.lang.String p1, int p2, int p3);
    com.powerbank.dto.MaintenanceResponse create(long p0, com.powerbank.dto.MaintenanceCreateRequest p1);
    com.powerbank.dto.MaintenanceResponse update(long p0, long p1, com.powerbank.dto.MaintenanceUpdateRequest p2);
}
