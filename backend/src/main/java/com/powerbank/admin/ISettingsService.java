package com.powerbank.admin;

/** Behaviour of {@link SettingsService}, so collaborators depend on the contract and not the class. */
public interface ISettingsService {

    java.util.Map<java.lang.String, java.lang.String> publicSettings();
    java.util.Map<java.lang.String, java.lang.String> read();
    java.util.Map<java.lang.String, java.lang.String> update(long p0, java.util.Map<java.lang.String, java.lang.String> p1);
}
