package com.powerbank.feature.admin.domain;

import com.powerbank.feature.admin.presentation.AuditLogResponse;
import com.powerbank.shared.web.PageResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Service
public class AuditQueryService {
    private final JdbcTemplate jdbc;
    public AuditQueryService(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    @Transactional(readOnly = true)
    public PageResponse<AuditLogResponse> list(String actor, String action, String entityType, String result, int page, int size) {
        page = Math.max(0, page); size = Math.min(100, Math.max(1, size));
        StringBuilder where = new StringBuilder(" WHERE 1=1");
        List<Object> args = new ArrayList<>();
        if (actor != null && !actor.isBlank()) { where.append(" AND u.full_name LIKE ?"); args.add("%" + actor.trim() + "%"); }
        if (action != null && !action.isBlank()) { where.append(" AND l.action LIKE ?"); args.add("%" + action.trim() + "%"); }
        if (entityType != null && !entityType.isBlank()) { where.append(" AND l.entity_type = ?"); args.add(entityType.trim()); }
        if (result != null && !result.isBlank()) { where.append(" AND l.result = ?"); args.add(result.trim().toUpperCase()); }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM audit_logs l LEFT JOIN users u ON u.id=l.actor_user_id" + where, Long.class, args.toArray());
        args.add(size); args.add((long) page * size);
        List<AuditLogResponse> rows = jdbc.query("""
                SELECT l.id, l.actor_user_id, u.full_name AS actor_name, l.action, l.entity_type,
                       l.entity_id, l.result, l.ip_address, CAST(l.details AS CHAR) AS details, l.created_at
                FROM audit_logs l LEFT JOIN users u ON u.id=l.actor_user_id
                """ + where + " ORDER BY l.created_at DESC, l.id DESC LIMIT ? OFFSET ?", (rs, i) ->
                new AuditLogResponse(rs.getLong("id"), toLong(rs.getObject("actor_user_id")),
                        rs.getString("actor_name"), rs.getString("action"), rs.getString("entity_type"),
                        rs.getString("entity_id"), rs.getString("result"), rs.getString("ip_address"),
                        rs.getString("details"), rs.getTimestamp("created_at").toInstant()), args.toArray());
        long count = total == null ? 0 : total;
        return new PageResponse<>(rows, page, size, count, (int) Math.ceil(count / (double) size));
    }

    private static Long toLong(Object val) {
        return val instanceof Number n ? n.longValue() : null;
    }
}
