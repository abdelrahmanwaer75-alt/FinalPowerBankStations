package com.powerbank.admin;
import com.powerbank.dto.StaffOption;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
@Service
public class AdminStaffService {
    private final JdbcTemplate jdbc;
    public AdminStaffService(JdbcTemplate jdbc){this.jdbc=jdbc;}
    @Transactional(readOnly=true)
    public List<StaffOption> list(){return jdbc.query("""
            SELECT u.id,u.full_name,u.email,MIN(r.name) AS role_name
            FROM users u JOIN user_roles ur ON ur.user_id=u.id JOIN roles r ON r.id=ur.role_id
            WHERE u.account_status='ACTIVE' AND r.is_enabled=TRUE
              AND r.name IN ('SUPER_ADMIN','ADMIN','STATION_MANAGER')
            GROUP BY u.id,u.full_name,u.email ORDER BY u.full_name
            """,(rs,i)->new StaffOption(rs.getLong("id"),rs.getString("full_name"),rs.getString("email"),rs.getString("role_name")));}
}
