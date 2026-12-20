package com.powerbank.controller;

import com.powerbank.admin.IAdminAccess;
import com.powerbank.security.CurrentUser;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

/** Reads the caller from the token and asks the access rules whether they may pass. */
@Component
public class StaffGuard implements IStaffGuard {

    private final IAdminAccess access;

    public StaffGuard(IAdminAccess access) {
        this.access = access;
    }

    @Override
    public long staff(Authentication auth) {
        long id = CurrentUser.id(auth);
        access.requireStaff(id);
        return id;
    }

    @Override
    public long superAdmin(Authentication auth) {
        long id = CurrentUser.id(auth);
        access.requireSuperAdmin(id);
        return id;
    }
}
