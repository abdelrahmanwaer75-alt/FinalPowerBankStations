package com.powerbank.admin;

/** Behaviour of {@link AdminStaffService}, so collaborators depend on the contract and not the class. */
public interface IAdminStaffService {

    java.util.List<com.powerbank.dto.StaffOption> list();
    void remove(long p0, long p1);
}
