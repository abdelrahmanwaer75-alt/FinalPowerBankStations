package com.powerbank.service;

/** Behaviour of {@link StationService}, so collaborators depend on the contract and not the class. */
public interface IStationService {

    java.util.List<com.powerbank.dto.StationResponse> listActive();
    java.util.List<com.powerbank.dto.StationResponse> nearby(double p0, double p1, double p2);
    com.powerbank.dto.StationResponse getActive(java.lang.Long p0);
    com.powerbank.dto.AvailabilityResponse availability(java.lang.Long p0);
}
