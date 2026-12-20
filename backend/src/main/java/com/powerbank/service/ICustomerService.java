package com.powerbank.service;

/** Behaviour of {@link CustomerService}, so collaborators depend on the contract and not the class. */
public interface ICustomerService {

    com.powerbank.dto.CustomerProfileResponse me(long p0);
    com.powerbank.dto.CustomerProfileResponse me(com.powerbank.entity.UserAccount p0);
    com.powerbank.dto.CustomerProfileResponse update(long p0, com.powerbank.dto.UpdateProfileRequest p1);
    void changePassword(long p0, com.powerbank.dto.ChangePasswordRequest p1);
}
