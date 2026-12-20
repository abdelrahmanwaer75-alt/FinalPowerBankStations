package com.powerbank.admin;

/** Behaviour of {@link StationSeedService}, so collaborators depend on the contract and not the class. */
public interface IStationSeedService {

    java.util.Map<java.lang.String, java.lang.Object> preview();
    java.util.Map<java.lang.String, java.lang.Object> status(java.lang.String p0);
    java.util.Map<java.lang.String, java.lang.Object> seed(java.lang.String p0);
    java.util.Map<java.lang.String, java.lang.Object> remove(java.lang.String p0);
}
