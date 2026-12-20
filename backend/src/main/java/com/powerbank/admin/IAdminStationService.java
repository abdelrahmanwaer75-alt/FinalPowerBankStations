package com.powerbank.admin;

/** Behaviour of {@link AdminStationService}, so collaborators depend on the contract and not the class. */
public interface IAdminStationService {

    java.util.List<com.powerbank.dto.StationResponse> all();
    com.powerbank.dto.StationResponse create(com.powerbank.dto.StationUpsertRequest p0);
    com.powerbank.dto.StationResponse update(long p0, com.powerbank.dto.StationUpsertRequest p1);
    com.powerbank.dto.StationResponse addPowerBanks(long p0, com.powerbank.dto.AddPowerBanksRequest p1);
}
