package com.powerbank.admin;

import com.powerbank.entity.UserAccount;
import com.powerbank.exception.ApiException;
import com.powerbank.repository.UserAccountRepository;
import com.powerbank.service.IAuthCodeDeliveryService;
import com.powerbank.service.INotificationService;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

/**
 * The side of a profile change the staff member drives: asking for it, proving a
 * new address, and telling the owners that a request is waiting. A request the
 * super admin has to decide on is opened here and decided in
 * {@link ProfileChangeApprovals}.
 */
@Service
public class ProfileChangeRequests implements IProfileChangeRequests {

    private final JdbcTemplate jdbc;
    private final UserAccountRepository users;
    private final IAdminAccess access;
    private final IAuthCodeDeliveryService codes;
    private final INotificationService notifications;

    public ProfileChangeRequests(JdbcTemplate jdbc, UserAccountRepository users, IAdminAccess access,
                                 IAuthCodeDeliveryService codes, INotificationService notifications) {
        this.jdbc = jdbc;
        this.users = users;
        this.access = access;
        this.codes = codes;
        this.notifications = notifications;
    }

    private void applyEmail(long userId, String email) {
        jdbc.update("UPDATE users SET email = ?, email_verified_at = CURRENT_TIMESTAMP WHERE id = ?",
                email, userId);
    }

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
                userId, ProfileChangeKinds.KIND_EMAIL);
        String code = ProfileChangeKinds.newCode();
        jdbc.update("INSERT INTO profile_change_requests (user_id, kind, new_value, code_hash, code_expires_at, status) "
                        + "VALUES (?, ?, ?, ?, ?, ?)",
                userId, ProfileChangeKinds.KIND_EMAIL, email, ProfileChangeKinds.hash(code), Instant.now().plus(10, ChronoUnit.MINUTES), ProfileChangeKinds.AWAITING_CODE);
        codes.deliverTo(email, user.getFullName(), "your new email address", code);
        return Map.of("status", ProfileChangeKinds.AWAITING_CODE, "sentTo", email,
                "message", "We sent a 6-digit code to " + email + ". Enter it to continue.");
    }
    public Map<String, Object> verifyEmailChange(long userId, String code) {
        Map<String, Object> request = openRequest(userId, ProfileChangeKinds.KIND_EMAIL, ProfileChangeKinds.AWAITING_CODE);
        long id = ((Number) request.get("id")).longValue();
        String stored = (String) request.get("code_hash");
        Instant expires = (Instant) request.get("code_expires_at");
        if (expires == null || expires.isBefore(Instant.now())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CODE", "This code is invalid or has expired.");
        }
        if (!ProfileChangeKinds.hash(code == null ? "" : code.trim()).equals(stored)) {
            jdbc.update("UPDATE profile_change_requests SET code_attempts = code_attempts + 1 WHERE id = ?", id);
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CODE", "This code is invalid or has expired.");
        }
        String newEmail = (String) request.get("new_value");
        if (access.isSuperAdmin(userId)) {
            applyEmail(userId, newEmail);
            jdbc.update("UPDATE profile_change_requests SET status = ?, decided_by = ?, decided_at = CURRENT_TIMESTAMP "
                    + "WHERE id = ?", ProfileChangeKinds.APPROVED, userId, id);
            return Map.of("status", ProfileChangeKinds.APPROVED, "email", newEmail,
                    "message", "Your email address is now " + newEmail + ".");
        }
        jdbc.update("UPDATE profile_change_requests SET status = ?, code_hash = NULL WHERE id = ?", ProfileChangeKinds.PENDING_APPROVAL, id);
        tellOwners(userId, "A staff member wants to change their email",
                "Approve or reject the change to " + newEmail + " from the staff page.");
        return Map.of("status", ProfileChangeKinds.PENDING_APPROVAL, "email", newEmail,
                "message", "The code is confirmed. The Super Admin has to approve the change.");
    }
    public Map<String, Object> changeName(long userId, String rawName) {
        String name = rawName == null ? "" : rawName.trim();
        if (name.length() < 2 || name.length() > 120) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_NAME", "Enter your full name.");
        }
        if (access.isSuperAdmin(userId)) {
            jdbc.update("UPDATE users SET full_name = ? WHERE id = ?", name, userId);
            return Map.of("status", ProfileChangeKinds.APPROVED, "name", name, "message", "Your name is updated.");
        }
        jdbc.update("UPDATE profile_change_requests SET status = 'REJECTED', note = 'Replaced by a newer request' "
                + "WHERE user_id = ? AND kind = ? AND status = 'PENDING_APPROVAL'", userId, ProfileChangeKinds.KIND_NAME);
        jdbc.update("INSERT INTO profile_change_requests (user_id, kind, new_value, status) VALUES (?, ?, ?, ?)",
                userId, ProfileChangeKinds.KIND_NAME, name, ProfileChangeKinds.PENDING_APPROVAL);
        tellOwners(userId, "A staff member wants to change their name",
                "Approve or reject the change to " + name + " from the staff page.");
        return Map.of("status", ProfileChangeKinds.PENDING_APPROVAL, "name", name,
                "message", "The Super Admin has to approve the new name.");
    }
    public Map<String, Object> changeMobile(long userId, String rawPhone) {
        String phone = rawPhone == null ? "" : rawPhone.trim();
        if (!phone.matches("^\\+?[0-9][0-9 ()-]{6,19}$")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PHONE", "Enter a valid mobile number.");
        }
        if (access.isSuperAdmin(userId)) {
            jdbc.update("UPDATE users SET phone = ? WHERE id = ?", phone, userId);
            return Map.of("status", ProfileChangeKinds.APPROVED, "phone", phone, "message", "Your mobile number is updated.");
        }
        jdbc.update("UPDATE profile_change_requests SET status = 'REJECTED', note = 'Replaced by a newer request' "
                + "WHERE user_id = ? AND kind = ? AND status = 'PENDING_APPROVAL'", userId, ProfileChangeKinds.KIND_MOBILE);
        jdbc.update("INSERT INTO profile_change_requests (user_id, kind, new_value, status) VALUES (?, ?, ?, ?)",
                userId, ProfileChangeKinds.KIND_MOBILE, phone, ProfileChangeKinds.PENDING_APPROVAL);
        tellOwners(userId, "A staff member wants to change their mobile number",
                "Approve or reject the change to " + phone + " from the staff page.");
        return Map.of("status", ProfileChangeKinds.PENDING_APPROVAL, "phone", phone,
                "message", "The Super Admin has to approve the new mobile number.");
    }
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
        return Map.of("status", ProfileChangeKinds.APPROVED, "role", role, "message", message);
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
}
