package com.powerbank.admin;

/** Behaviour of {@link ReportsService}, so collaborators depend on the contract and not the class. */
public interface IReportsService {

    java.util.Map<java.lang.String, java.lang.Object> summary();
    java.util.List<java.util.Map<java.lang.String, java.lang.Object>> monthly(int p0);
    java.util.List<java.util.Map<java.lang.String, java.lang.Object>> stationUsage();
}
