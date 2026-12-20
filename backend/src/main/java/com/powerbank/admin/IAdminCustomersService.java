package com.powerbank.admin;

/** Behaviour of {@link AdminCustomersService}, so collaborators depend on the contract and not the class. */
public interface IAdminCustomersService {

    java.util.Map<java.lang.String, java.lang.Object> overview(long p0, java.lang.String p1, int p2, int p3);
    java.util.Map<java.lang.String, java.lang.Object> delete(long p0, long p1);
    java.util.Map<java.lang.String, java.lang.Object> summary();
}
