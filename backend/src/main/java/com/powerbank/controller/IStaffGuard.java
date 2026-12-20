package com.powerbank.controller;

import org.springframework.security.core.Authentication;

/** The role check every staff endpoint performs before it does anything. */
public interface IStaffGuard {

    long staff(Authentication auth);

    long superAdmin(Authentication auth);
}
