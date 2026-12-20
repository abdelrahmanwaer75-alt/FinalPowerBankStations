package com.powerbank.admin;

/** Behaviour of {@link StationLanguageService}, so collaborators depend on the contract and not the class. */
public interface IStationLanguageService {

    java.util.Map<java.lang.String, java.lang.Object> fillExisting();
    java.util.Map<java.lang.String, java.lang.Object> coverage();
}
