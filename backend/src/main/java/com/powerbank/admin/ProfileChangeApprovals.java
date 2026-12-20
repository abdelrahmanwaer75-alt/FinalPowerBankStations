package com.powerbank.admin;

import com.powerbank.exception.ApiException;
import com.powerbank.repository.UserAccountRepository;
import com.powerbank.service.INotificationService;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

/**
 * The side of a profile change the owner drives: what is waiting, and the decision
 * that puts it in place. Reaching this class is what a super admin does; the
 * request itself is opened in {@link ProfileChangeRequests}.
 */
@Service
public class ProfileChangeApprovals implements IProfileChangeApprovals {

    private final JdbcTemplate jdbc;
    private final UserAccountRepository users;
    private final IAdminAccess access;
    private final INotificationService notifications;

    public ProfileChangeApprovals(JdbcTemplate jdbc, UserAccountRepository users, IAdminAccess access,
                                  INotificationService notifications) {
        this.jdbc = jdbc;
        this.users = users;
        this.access = access;
        this.notifications = notifications;
    }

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
                ProfileChangeKinds.PENDING_APPROVAL);
    }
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
        if (!ProfileChangeKinds.PENDING_APPROVAL.equals(row.get("status"))) {
            throw new ApiException(HttpStatus.CONFLICT, "CHANGE_ALREADY_DECIDED", "That request was already decided.");
        }
        long userId = ((Number) row.get("userId")).longValue();
        String value = (String) row.get("newValue");
        if (approve) {
            if (ProfileChangeKinds.KIND_EMAIL.equals(row.get("kind"))) {
                if (users.existsByEmailIgnoreCaseAndSpace(value, "STAFF")) {
                    throw new ApiException(HttpStatus.CONFLICT, "EMAIL_TAKEN",
                            "Another staff account took this email while the request was waiting.");
                }
                applyEmail(userId, value);
            } else if (ProfileChangeKinds.KIND_MOBILE.equals(row.get("kind"))) {
                jdbc.update("UPDATE users SET phone = ? WHERE id = ?", value, userId);
            } else {
                jdbc.update("UPDATE users SET full_name = ? WHERE id = ?", value, userId);
            }
        }
        jdbc.update("UPDATE profile_change_requests SET status = ?, decided_by = ?, decided_at = CURRENT_TIMESTAMP, "
                        + "note = ? WHERE id = ?",
                approve ? ProfileChangeKinds.APPROVED : ProfileChangeKinds.REJECTED, actorId, note, id);
        notifications.notifyInApp(userId,
                approve ? "Your profile change was approved" : "Your profile change was rejected",
                approve ? "Your new details are in place." : "The Super Admin rejected the change" +
                        (note == null || note.isBlank() ? "." : ": " + note));
        return Map.of("status", approve ? ProfileChangeKinds.APPROVED : ProfileChangeKinds.REJECTED);
    }
    private void applyEmail(long userId, String email) {
        jdbc.update("UPDATE users SET email = ?, email_verified_at = CURRENT_TIMESTAMP WHERE id = ?",
                email, userId);
    }
}
