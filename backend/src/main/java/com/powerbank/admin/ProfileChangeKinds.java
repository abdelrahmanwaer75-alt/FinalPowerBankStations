package com.powerbank.admin;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;

/** The vocabulary a profile change is written in: what it changes and where it stands. */
public final class ProfileChangeKinds {

    public static final String KIND_NAME = "NAME";
    public static final String KIND_EMAIL = "EMAIL";
    public static final String KIND_MOBILE = "MOBILE";

    public static final String AWAITING_CODE = "AWAITING_CODE";
    public static final String PENDING_APPROVAL = "PENDING_APPROVAL";
    public static final String APPROVED = "APPROVED";
    public static final String REJECTED = "REJECTED";

    private ProfileChangeKinds() {
    }

    public static String newCode() {
        return String.format("%06d", new SecureRandom().nextInt(1_000_000));
    }

    public static String hash(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(digest);
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }
}
