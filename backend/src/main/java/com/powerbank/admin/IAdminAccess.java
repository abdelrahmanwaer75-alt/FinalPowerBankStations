package com.powerbank.admin;

/** Behaviour of {@link AdminAccess}, so collaborators depend on the contract and not the class. */
public interface IAdminAccess {

    void requireStaff(long p0);
    boolean isSuperAdmin(long p0);
    void requireSuperAdmin(long p0);
}
