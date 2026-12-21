package com.powerbank.feature.customer.data;

import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "users")
public class UserAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "full_name", nullable = false, length = 120)
    private String fullName;

    @Column(nullable = false, length = 190)
    private String email;

    /** Which world the account belongs to: CUSTOMER or STAFF. The email is unique within a world. */
    @Column(nullable = false, length = 20)
    private String space = "CUSTOMER";

    @Column(unique = true, length = 20)
    private String phone;

    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "account_status", nullable = false, length = 30)
    private AccountStatus accountStatus = AccountStatus.PENDING_VERIFICATION;

    @Column(name = "email_verified_at")
    private Instant emailVerifiedAt;

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    /** Set when the account was deleted by the owner. The row stays so its history keeps an owner. */
    @Column(name = "deleted_at")
    private Instant deletedAt;

    @Column(name = "auth_version", nullable = false)
    private int authVersion;

    @Column(name = "totp_secret", length = 64)
    private String totpSecret;

    @Column(name = "totp_enabled_at")
    private Instant totpEnabledAt;

    // Defaults match the database defaults. They must be set here, because Hibernate writes NULL
    // explicitly for unset fields and the database rejects NULL in these columns.
    @Column(name = "language_preference", nullable = false, length = 2)
    private String languagePreference = "EN";

    @Column(name = "theme_preference", nullable = false, length = 5)
    private String themePreference = "LIGHT";

    @Column(name = "created_at", insertable = false, updatable = false)
    private Instant createdAt;

    protected UserAccount() {}

    public UserAccount(String fullName, String email, String phone, String passwordHash) {
        this.fullName = fullName;
        this.email = email;
        this.phone = phone;
        this.passwordHash = passwordHash;
    }

    public Long getId() { return id; }
    public String getFullName() { return fullName; }
    public String getEmail() { return email; }
    public String getSpace() { return space; }
    public void setSpace(String space) { this.space = space; }
    public String getPhone() { return phone; }
    public String getPasswordHash() { return passwordHash; }
    public AccountStatus getAccountStatus() { return accountStatus; }
    public void setAccountStatus(AccountStatus status) { this.accountStatus = status; }
    public Instant getDeletedAt() { return deletedAt; }
    public void setDeletedAt(Instant value) { this.deletedAt = value; }
    public boolean isDeleted() { return deletedAt != null; }

    public Instant getEmailVerifiedAt() { return emailVerifiedAt; }
    public void setEmailVerifiedAt(Instant t) { this.emailVerifiedAt = t; }
    public Instant getLastLoginAt() { return lastLoginAt; }
    public int getAuthVersion() { return authVersion; }
    public void revokeSessions() { this.authVersion++; }

    public String getTotpSecret() { return totpSecret; }
    public void setTotpSecret(String secret) { this.totpSecret = secret; }
    public java.time.Instant getTotpEnabledAt() { return totpEnabledAt; }
    public void setTotpEnabledAt(java.time.Instant at) { this.totpEnabledAt = at; }
    public boolean isTwoFactorEnabled() { return totpSecret != null && !totpSecret.isBlank() && totpEnabledAt != null; }
    public void setLastLoginAt(Instant t) { this.lastLoginAt = t; }
    public Instant getCreatedAt() { return createdAt; }
    public String getLanguagePreference() { return languagePreference; }
    public String getThemePreference() { return themePreference; }
    public void setFullName(String fullName) { this.fullName = fullName; }
    public void setPhone(String phone) { this.phone = phone; }
    public void setPasswordHash(String hash) { this.passwordHash = hash; }
    public void setLanguagePreference(String v) { this.languagePreference = v; }
    public void setThemePreference(String v) { this.themePreference = v; }
}
