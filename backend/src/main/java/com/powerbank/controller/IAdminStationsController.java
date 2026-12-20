package com.powerbank.controller;

/** Behaviour of {@link AdminStationsController}, so collaborators depend on the contract and not the class. */
public interface IAdminStationsController {

    java.util.List<com.powerbank.dto.StationResponse> allStations(org.springframework.security.core.Authentication p0);
    java.util.Map<java.lang.String, java.lang.Object> overview(org.springframework.security.core.Authentication p0);
    org.springframework.http.ResponseEntity<com.powerbank.dto.StationResponse> createStation(org.springframework.security.core.Authentication p0, com.powerbank.dto.StationUpsertRequest p1);
    com.powerbank.dto.StationResponse updateStation(org.springframework.security.core.Authentication p0, java.lang.Long p1, com.powerbank.dto.StationUpsertRequest p2);
    com.powerbank.dto.StationResponse addPowerBanks(org.springframework.security.core.Authentication p0, java.lang.Long p1, com.powerbank.dto.AddPowerBanksRequest p2);
    java.util.List<com.powerbank.dto.PowerBankStatusEventResponse> powerBankStatusHistory(org.springframework.security.core.Authentication p0, java.lang.Long p1);
}
