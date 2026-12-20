package com.powerbank.admin;

/** Behaviour of {@link AdminWalletController}, so collaborators depend on the contract and not the class. */
public interface IAdminWalletController {

    java.util.Map<java.lang.String, java.lang.Object> overview(org.springframework.security.core.Authentication p0);
    org.springframework.http.ResponseEntity<byte[]> receipt(org.springframework.security.core.Authentication p0, long p1);
    com.powerbank.service.WalletSettings.Settings currentSettings(org.springframework.security.core.Authentication p0);
    com.powerbank.service.WalletSettings.Settings saveSettings(org.springframework.security.core.Authentication p0, com.powerbank.admin.AdminWalletController.SettingsRequest p1);
    java.util.Map<java.lang.String, java.lang.Object> enabled(org.springframework.security.core.Authentication p0);
    java.util.Map<java.lang.String, java.lang.Object> setEnabled(org.springframework.security.core.Authentication p0, java.util.Map<java.lang.String, java.lang.Object> p1);
    java.util.List<com.powerbank.service.WalletService.TopUp> topUps(org.springframework.security.core.Authentication p0);
    com.powerbank.service.WalletService.TopUp approve(org.springframework.security.core.Authentication p0, long p1, com.powerbank.admin.AdminWalletController.DecisionRequest p2);
    com.powerbank.service.WalletService.TopUp reject(org.springframework.security.core.Authentication p0, long p1, com.powerbank.admin.AdminWalletController.DecisionRequest p2);
    com.powerbank.dto.ActionResponse adjust(org.springframework.security.core.Authentication p0, long p1, com.powerbank.admin.AdminWalletController.AdjustRequest p2);
    java.util.Map<java.lang.String, java.lang.Object> account(org.springframework.security.core.Authentication p0, long p1);
}
