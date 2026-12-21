package com.powerbank.feature.admin.domain;
import com.powerbank.feature.customer.presentation.StaffOption;
import com.powerbank.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class AdminStaffService {
    private final JdbcTemplate jdbc;
    private final AdminAccess access;
    private final PasswordEncoder passwordEncoder;
    private final AuditService audit;

    public AdminStaffService(JdbcTemplate jdbc, AdminAccess access,
                             PasswordEncoder passwordEncoder, AuditService audit) {
        this.jdbc = jdbc;
        this.access = access;
        this.passwordEncoder = passwordEncoder;
        this.audit = audit;
    }

    @Transactional(readOnly=true)
    public List<StaffOption> list(){return jdbc.query("""
            SELECT u.id,u.full_name,u.email,
                   CASE WHEN SUM(r.name = 'SUPER_ADMIN') > 0
                        THEN 'SUPER_ADMIN' ELSE MIN(r.name) END AS role_name
            FROM users u JOIN user_roles ur ON ur.user_id=u.id JOIN roles r ON r.id=ur.role_id
            WHERE u.account_status='ACTIVE' AND u.space='STAFF' AND r.is_enabled=TRUE
              AND r.name IN ('SUPER_ADMIN','ADMIN','STATION_MANAGER')
            GROUP BY u.id,u.full_name,u.email ORDER BY u.full_name
            """,(rs,i)->new StaffOption(rs.getLong("id"),rs.getString("full_name"),rs.getString("email"),rs.getString("role_name")));}

    @Transactional
    public void remove(long actorId, long targetId) {
        access.requireSuperAdmin(actorId);
        if (actorId == targetId) {
            throw new ApiException(HttpStatus.CONFLICT, "CANNOT_REMOVE_SELF",
                    "The Super Admin cannot remove their own account.");
        }

        List<String> roles = jdbc.query("""
                SELECT r.name
                FROM users u
                JOIN user_roles ur ON ur.user_id = u.id
                JOIN roles r ON r.id = ur.role_id
                WHERE u.id = ?
                FOR UPDATE
                """, (rs, row) -> rs.getString("name"), targetId);
        if (roles.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "STAFF_ACCOUNT_NOT_FOUND",
                    "The staff account was not found.");
        }
        if (roles.contains("SUPER_ADMIN")) {
            throw new ApiException(HttpStatus.CONFLICT, "CANNOT_REMOVE_SUPER_ADMIN",
                    "A Super Admin account cannot be removed through staff management.");
        }
        if (!roles.contains("ADMIN") && !roles.contains("STATION_MANAGER")) {
            throw new ApiException(HttpStatus.NOT_FOUND, "STAFF_ACCOUNT_NOT_FOUND",
                    "The account does not have an admin or staff role.");
        }

        String anonymizedEmail = "removed-staff-" + targetId + "@invalid.example";
        String unusablePasswordHash = passwordEncoder.encode(UUID.randomUUID().toString());
        int updated = jdbc.update("""
                UPDATE users
                SET full_name = ?, email = ?, phone = NULL, password_hash = ?,
                    account_status = 'SUSPENDED', auth_version = auth_version + 1,
                    profile_image_path = NULL
                WHERE id = ?
                """, "Removed staff " + targetId, anonymizedEmail, unusablePasswordHash, targetId);
        if (updated == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "STAFF_ACCOUNT_NOT_FOUND",
                    "The staff account was not found.");
        }

        jdbc.update("""
                UPDATE admin_account_requests
                SET full_name = ?, email = ?, phone = NULL, password_hash = NULL
                WHERE created_user_id = ?
                """, "Removed staff " + targetId, anonymizedEmail, targetId);
        jdbc.update("DELETE FROM auth_tokens WHERE user_id = ?", targetId);
        jdbc.update("""
                DELETE ur FROM user_roles ur
                JOIN roles r ON r.id = ur.role_id
                WHERE ur.user_id = ? AND r.name IN ('ADMIN', 'STATION_MANAGER')
                """, targetId);
        audit.success(actorId, "STAFF_ACCOUNT_REMOVED", "users", targetId,
                "{\"message\":\"Staff access removed; personal account details anonymized.\"}");
    }
}
