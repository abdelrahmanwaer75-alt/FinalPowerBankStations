package com.powerbank.admin;

/** Behaviour of {@link StationThinningService}, so collaborators depend on the contract and not the class. */
public interface IStationThinningService {

    java.util.Map<java.lang.String, java.lang.Object> preview(int p0);
    java.util.Map<java.lang.String, java.lang.Object> apply(int p0);
}
