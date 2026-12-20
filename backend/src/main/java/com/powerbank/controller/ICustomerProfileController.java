package com.powerbank.controller;

/** Behaviour of {@link CustomerProfileController}, so collaborators depend on the contract and not the class. */
public interface ICustomerProfileController {

    com.powerbank.dto.CustomerProfileResponse me(org.springframework.security.core.Authentication p0, jakarta.servlet.http.HttpServletRequest p1);
    com.powerbank.dto.BootstrapResponse bootstrap(org.springframework.security.core.Authentication p0, jakarta.servlet.http.HttpServletRequest p1);
    com.powerbank.dto.CustomerProfileResponse update(org.springframework.security.core.Authentication p0, com.powerbank.dto.UpdateProfileRequest p1);
    com.powerbank.dto.CustomerProfileResponse uploadAvatar(org.springframework.security.core.Authentication p0, org.springframework.web.multipart.MultipartFile p1);
    org.springframework.http.ResponseEntity<byte[]> avatar(org.springframework.security.core.Authentication p0);
    com.powerbank.dto.CustomerProfileResponse removeAvatar(org.springframework.security.core.Authentication p0);
    void changePassword(org.springframework.security.core.Authentication p0, com.powerbank.dto.ChangePasswordRequest p1);
    java.util.Map<java.lang.String, java.lang.Object> points(org.springframework.security.core.Authentication p0);
}
