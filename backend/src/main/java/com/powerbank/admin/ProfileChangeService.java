package com.powerbank.admin;
import com.powerbank.service.IAuthCodeDeliveryService;
import com.powerbank.service.INotificationService;

import com.powerbank.entity.UserAccount;
import com.powerbank.exception.ApiException;
import com.powerbank.repository.UserAccountRepository;
import com.powerbank.service.AuthCodeDeliveryService;
import com.powerbank.service.NotificationService;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

/**
 * Changing a staff member's own name or email.
 *
 * A new email is proven before it is used: a six-digit code goes to the new address,
 * and only the person holding that inbox can enter it. The super admin's own change
 * takes effect there and then. Any other admin's change becomes a request the super
 * admin accepts or rejects, because a staff identity is the owner's to control.
 */
@Service
public class ProfileChangeService implements IProfileChangeService {

    public static final String KIND_NAME = "NAME";
    public static final String KIND_EMAIL = "EMAIL";
    public static final String KIND_MOBILE = "MOBILE";

    private static final String AWAITING_CODE = "AWAITING_CODE";
    private static final String PENDING_APPROVAL = "PENDING_APPROVAL";
    private static final String APPROVED = "APPROVED";
    private static final String REJECTED = "REJECTED";

    private final JdbcTemplate jdbc;
    private final UserAccountRepository users;
    private final IAdminAccess access;
    private final IAuthCodeDeliveryService codes;
    private final INotificationService notifications;

    public ProfileChangeService(JdbcTemplate jdbc, UserAccountRepository users, IAdminAccess access,
                                IAuthCodeDeliveryService codes, INotificationService notifications) {
        this.jdbc = jdbc;
        this.users = users;
        this.access = access;
        this.codes = codes;
        this.notifications = notifications;
    }

    /** What this account is waiting on right now, so the profile page can show it. */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> mine(long userId) {
        return jdbc.query("SELECT id, kind, new_value, status, requested_at, decided_at, note "
                        + "FROM profile_change_requests WHERE user_id = ? ORDER BY id DESC LIMIT 20",
                (rs, i) -> Map.of(
                        "id", rs.getLong("id"),
                        "kind", rs.getString("kind"),
                        "newValue", rs.getString("new_value"),
                        "status", rs.getString("status"),
                        "requestedAt", String.valueOf(rs.getTimestamp("requested_at")),
                        "note", rs.getString("note") == null ? "" : rs.getString("note")),
                userId);
    }

    /** Step one of an email change: send a code to the address they want to move to. */
    @Transactional
    public Map<String, Object> startEmailChange(long userId, String rawEmail) {
        String email = rawEmail == null ? "" : rawEmail.trim().toLowerCase();
        if (!email.contains("@") || email.length() < 5 || email.length() > 190) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_EMAIL", "Enter a valid email address.");
        }
        UserAccount user = requireUser(userId);
        if (email.equalsIgnoreCase(user.getEmail())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "SAME_EMAIL", "That is already your email address.");
        }
        if (users.existsByEmailIgnoreCaseAndSpace(email, "STAFF")) {
            throw new ApiException(HttpStatus.CONFLICT, "EMAIL_TAKEN", "Another staff account already uses this email.");
        }
        jdbc.update("UPDATE profile_change_requests SET status = 'REJECTED', note = 'Replaced by a newer request' "
                + "WHERE user_id = ? AND kind = ? AND status IN ('AWAITING_CODE','PENDING_APPROVAL')",
                userId, KIND_EMAIL);
        String code = newCode();
        jdbc.update("INSERT INTO profile_change_requests (user_id, kind, new_value, code_hash, code_expires_at, status) "
                        + "VALUES (?, ?, ?, ?, ?, ?)",
                userId, KIND_EMAIL, email, hash(code), Instant.now().plus(10, ChronoUnit.MINUTES), AWAITING_CODE);
        codes.deliverTo(email, user.getFullName(), "your new email address", code);
        return Map.of("status", AWAITING_CODE, "sentTo", email,
                "message", "We sent a 6-digit code to " + email + ". Enter it to continue.");
    }

    /** Step two: the code proves the new address; then it applies, or goes to the owner. */
    @Transactional
    public Map<String, Object> verifyEmailChange(long userId, String code) {
        Map<String, Object> request = openRequest(userId, KIND_EMAIL, AWAITING_CODE);
        long id = ((Number) request.get("id")).longValue();
        String stored = (String) request.get("code_hash");
        Instant expires = (Instant) request.get("code_expires_at");
        if (expires == null || expires.isBefore(Instant.now())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CODE", "This code is invalid or has expired.");
        }
        if (!hash(code == null ? "" : code.trim()).equals(stored)) {
            jdbc.update("UPDATE profile_change_requests SET code_attempts = code_attempts + 1 WHERE id = ?", id);
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CODE", "This code is invalid or has expired.");
        }
        String newEmail = (String) request.get("new_value");
        if (access.isSuperAdmin(userId)) {
            applyEmail(userId, newEmail);
            jdbc.update("UPDATE profile_change_requests SET status = ?, decided_by = ?, decided_at = CURRENT_TIMESTAMP "
                    + "WHERE id = ?", APPROVED, userId, id);
            return Map.of("status", APPROVED, "email", newEmail,
                    "message", "Your email address is now " + newEmail + ".");
        }
        jdbc.update("UPDATE profile_change_requests SET status = ?, code_hash = NULL WHERE id = ?", PENDING_APPROVAL, id);
        tellOwners(userId, "A staff member wants to change their email",
                "Approve or reject the change to " + newEmail + " from the staff page.");
        return Map.of("status", PENDING_APPROVAL, "email", newEmail,
                "message", "The code is confirmed. The Super Admin has to approve the change.");
    }

    /** A name change: the owner's own takes effect at once, anyone else's waits for the owner. */
    @Transactional
    public Map<String, Object> changeName(long userId, String rawName) {
        String name = rawName == null ? "" : rawName.trim();
        if (name.length() < 2 || name.length() > 120) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_NAME", "Enter your full name.");
        }
        if (access.isSuperAdmin(userId)) {
            jdbc.update("UPDATE users SET full_name = ? WHERE id = ?", name, userId);
            return Map.of("status", APPROVED, "name", name, "message", "Your name is updated.");
        }
        jdbc.update("UPDATE profile_change_requests SET status = 'REJECTED', note = 'Replaced by a newer request' "
                + "WHERE user_id = ? AND kind = ? AND status = 'PENDING_APPROVAL'", userId, KIND_NAME);
        jdbc.update("INSERT INTO profile_change_requests (user_id, kind, new_value, status) VALUES (?, ?, ?, ?)",
                userId, KIND_NAME, name, PENDING_APPROVAL);
        tellOwners(userId, "A staff member wants to change their name",
                "Approve or reject the change to " + name + " from the staff page.");
        return Map.of("status", PENDING_APPROVAL, "name", name,
                "message", "The Super Admin has to approve the new name.");
    }

    /**
     * A mobile number: the owner's own takes effect at once, anyone else's waits for the owner.
     * A number is contact detail, not identity, so it needs no code, only the owner's word.
     */
    @Transactional
    public Map<String, Object> changeMobile(long userId, String rawPhone) {
        String phone = rawPhone == null ? "" : rawPhone.trim();
        if (!phone.matches("^\\+?[0-9][0-9 ()-]{6,19}$")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PHONE", "Enter a valid mobile number.");
        }
        if (access.isSuperAdmin(userId)) {
            jdbc.update("UPDATE users SET phone = ? WHERE id = ?", phone, userId);
            return Map.of("status", APPROVED, "phone", phone, "message", "Your mobile number is updated.");
        }
        jdbc.update("UPDATE profile_change_requests SET status = 'REJECTED', note = 'Replaced by a newer request' "
                + "WHERE user_id = ? AND kind = ? AND status = 'PENDING_APPROVAL'", userId, KIND_MOBILE);
        jdbc.update("INSERT INTO profile_change_requests (user_id, kind, new_value, status) VALUES (?, ?, ?, ?)",
                userId, KIND_MOBILE, phone, PENDING_APPROVAL);
        tellOwners(userId, "A staff member wants to change their mobile number",
                "Approve or reject the change to " + phone + " from the staff page.");
        return Map.of("status", PENDING_APPROVAL, "phone", phone,
                "message", "The Super Admin has to approve the new mobile number.");
    }

    /** The owner's own role. Only the owner decides this, and it applies at once. */
    @Transactional
    public Map<String, Object> changeRole(long userId, String rawRole) {
        access.requireSuperAdmin(userId);
        String role = rawRole == null ? "" : rawRole.trim().toUpperCase();
        if (!role.equals("SUPER_ADMIN") && !role.equals("ADMIN") && !role.equals("STATION_MANAGER")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_ROLE", "Choose a staff role.");
        }
        List<Long> roleIds = jdbc.queryForList(
                "SELECT id FROM roles WHERE name = ? AND is_enabled = true", Long.class, role);
        if (roleIds.isEmpty()) {
            throw new ApiException(HttpStatus.CONFLICT, "ROLE_MISSING", "That role is not available.");
        }
        jdbc.update("DELETE ur FROM user_roles ur JOIN roles r ON r.id = ur.role_id "
                + "WHERE ur.user_id = ? AND r.name IN ('SUPER_ADMIN','ADMIN','STATION_MANAGER')", userId);
        jdbc.update("INSERT INTO user_roles (user_id, role_id) VALUES (?, ?)", userId, roleIds.get(0));
        String message = role.equals("SUPER_ADMIN")
                ? "Your role is now Super Admin."
                : "Your role is now " + role + ". No one else holds Super Admin, so nobody can approve staff changes until you give that role to an account you control.";
        return Map.of("status", APPROVED, "role", role, "message", message);
    }

    /** What the owner has to decide. */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> pending(long actorId) {
        access.requireSuperAdmin(actorId);
        return jdbc.query("SELECT p.id, p.kind, p.new_value, p.requested_at, u.full_name, u.email "
                        + "FROM profile_change_requests p JOIN users u ON u.id = p.user_id "
                        + "WHERE p.status = ? ORDER BY p.id ASC",
                (rs, i) -> Map.of(
                        "id", rs.getLong("id"),
                        "kind", rs.getString("kind"),
                        "newValue", rs.getString("new_value"),
                        "currentName", rs.getString("full_name"),
                        "currentEmail", rs.getString("email"),
                        "requestedAt", String.valueOf(rs.getTimestamp("requested_at"))),
                PENDING_APPROVAL);
    }

    @Transactional
    public Map<String, Object> decide(long actorId, long id, boolean approve, String note) {
        access.requireSuperAdmin(actorId);
        List<Map<String, Object>> rows = jdbc.query(
                "SELECT user_id, kind, new_value, status FROM profile_change_requests WHERE id = ?",
                (rs, i) -> Map.of(
                        "userId", rs.getLong("user_id"),
                        "kind", rs.getString("kind"),
                        "newValue", rs.getString("new_value"),
                        "status", rs.getString("status")),
                id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "CHANGE_NOT_FOUND", "That request no longer exists.");
        }
        Map<String, Object> row = rows.get(0);
        if (!PENDING_APPROVAL.equals(row.get("status"))) {
            throw new ApiException(HttpStatus.CONFLICT, "CHANGE_ALREADY_DECIDED", "That request was already decided.");
        }
        long userId = ((Number) row.get("userId")).longValue();
        String value = (String) row.get("newValue");
        if (approve) {
            if (KIND_EMAIL.equals(row.get("kind"))) {
                if (users.existsByEmailIgnoreCaseAndSpace(value, "STAFF")) {
                    throw new ApiException(HttpStatus.CONFLICT, "EMAIL_TAKEN",
                            "Another staff account took this email while the request was waiting.");
                }
                applyEmail(userId, value);
            } else if (KIND_MOBILE.equals(row.get("kind"))) {
                jdbc.update("UPDATE users SET phone = ? WHERE id = ?", value, userId);
            } else {
                jdbc.update("UPDATE users SET full_name = ? WHERE id = ?", value, userId);
            }
        }
        jdbc.update("UPDATE profile_change_requests SET status = ?, decided_by = ?, decided_at = CURRENT_TIMESTAMP, "
                        + "note = ? WHERE id = ?",
                approve ? APPROVED : REJECTED, actorId, note, id);
        notifications.notifyInApp(userId,
                approve ? "Your profile change was approved" : "Your profile change was rejected",
                approve ? "Your new details are in place." : "The Super Admin rejected the change" +
                        (note == null || note.isBlank() ? "." : ": " + note));
        return Map.of("status", approve ? APPROVED : REJECTED);
    }

    // ------------------------------------------------------------------ helpers

    private void applyEmail(long userId, String email) {
        jdbc.update("UPDATE users SET email = ?, email_verified_at = CURRENT_TIMESTAMP WHERE id = ?",
                email, userId);
    }

    private void tellOwners(long userId, String title, String body) {
        try {
            List<Long> owners = jdbc.queryForList(
                    "SELECT DISTINCT ur.user_id FROM user_roles ur JOIN roles r ON r.id = ur.role_id "
                            + "WHERE r.name = 'SUPER_ADMIN'", Long.class);
            for (Long owner : owners) {
                if (owner != userId) notifications.notifyInApp(owner, title, body);
            }
        } catch (RuntimeException ignored) {
            // A missing notice must never fail the change itself.
        }
    }

    private Map<String, Object> openRequest(long userId, String kind, String status) {
        List<Map<String, Object>> rows = jdbc.query(
                "SELECT id, new_value, code_hash, code_expires_at FROM profile_change_requests "
                        + "WHERE user_id = ? AND kind = ? AND status = ? ORDER BY id DESC LIMIT 1",
                (rs, i) -> Map.of(
                        "id", rs.getLong("id"),
                        "new_value", rs.getString("new_value"),
                        "code_hash", rs.getString("code_hash") == null ? "" : rs.getString("code_hash"),
                        "code_expires_at", rs.getTimestamp("code_expires_at") == null
                                ? Instant.EPOCH : rs.getTimestamp("code_expires_at").toInstant()),
                userId, kind, status);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NO_OPEN_CHANGE",
                    "Start the change first, then enter the code we sent.");
        }
        return rows.get(0);
    }

    private UserAccount requireUser(long userId) {
        return users.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "NOT_AUTHENTICATED", "Please sign in first"));
    }

    private static String newCode() {
        return String.format("%06d", new SecureRandom().nextInt(1_000_000));
    }

    private static String hash(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(digest);
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }
}
