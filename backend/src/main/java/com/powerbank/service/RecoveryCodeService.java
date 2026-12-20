package com.powerbank.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Single-use recovery codes: the way back in when the phone with the authenticator is gone.
 * Codes are stored as SHA-256 hashes, shown in plain only once, and burned as they are used.
 */
@Service
@Transactional
public class RecoveryCodeService implements IRecoveryCodeService {

    private static final int COUNT = 8;
    private static final String ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";
    private final SecureRandom random = new SecureRandom();
    private final JdbcTemplate jdbc;

    public RecoveryCodeService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Replaces every code the account had, and returns the new ones in plain for the one-time display. */
    public List<String> issue(long userId) {
        jdbc.update("DELETE FROM user_recovery_codes WHERE user_id = ?", userId);
        List<String> plain = new ArrayList<>(COUNT);
        for (int index = 0; index < COUNT; index++) {
            String code = newCode();
            plain.add(code);
            jdbc.update("INSERT INTO user_recovery_codes (user_id, code_hash, created_at) VALUES (?, ?, ?)",
                    userId, hash(code), java.sql.Timestamp.from(Instant.now()));
        }
        return plain;
    }

    /** Burns the matching unused code. Returns false when the code is unknown or already used. */
    public boolean consume(long userId, String code) {
        String normalised = normalise(code);
        if (normalised.isEmpty()) return false;
        Integer updated = jdbc.update(
                "UPDATE user_recovery_codes SET used_at = ? WHERE user_id = ? AND code_hash = ? AND used_at IS NULL",
                java.sql.Timestamp.from(Instant.now()), userId, hash(normalised));
        return updated != null && updated > 0;
    }

    @Transactional(readOnly = true)
    public long remaining(long userId) {
        Long count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM user_recovery_codes WHERE user_id = ? AND used_at IS NULL",
                Long.class, userId);
        return count == null ? 0 : count;
    }

    public void clear(long userId) {
        jdbc.update("DELETE FROM user_recovery_codes WHERE user_id = ?", userId);
    }

    private String newCode() {
        StringBuilder builder = new StringBuilder(9);
        for (int index = 0; index < 8; index++) {
            if (index == 4) builder.append('-');
            builder.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return builder.toString();
    }

    /** People paste codes with spaces or lower case; store and compare the bare characters. */
    private String normalise(String code) {
        if (code == null) return "";
        return code.toUpperCase().replaceAll("[^A-Z0-9]", "");
    }

    private String hash(String code) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(normalise(code).getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(bytes.length * 2);
            for (byte value : bytes) hex.append(String.format("%02x", value));
            return hex.toString();
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }
}
