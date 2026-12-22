package com.powerbank.feature.admin.domain;

import com.powerbank.config.CrackMeasureSchema;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.Map;

@Service
public class ReportsService {
    private final JdbcTemplate jdbc;
    public ReportsService(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    @Transactional(readOnly = true)
    public Map<String, Object> summary() {
        return jdbc.queryForMap("""
                SELECT
                  (SELECT COUNT(*) FROM stations) AS station_count,
                  (SELECT COUNT(*) FROM stations WHERE status='ACTIVE') AS active_stations,
                  (SELECT COUNT(*) FROM powerbanks WHERE status='AVAILABLE') AS available_powerbanks,
                  (SELECT COUNT(*) FROM rentals WHERE status='ACTIVE') AS active_rentals,
                  (SELECT COUNT(*) FROM rentals WHERE status='COMPLETED') AS completed_rentals,
                  (SELECT COALESCE(SUM(final_cost),0) FROM rentals WHERE status='COMPLETED') AS revenue_total,
                  (SELECT COUNT(*) FROM returns WHERE status IN ('PENDING_REVIEW','REQUIRES_MANUAL_REVIEW')) AS pending_returns,
                  (SELECT COUNT(*) FROM maintenance_requests WHERE status IN ('OPEN','ASSIGNED','IN_PROGRESS')) AS open_maintenance
                """);
    }
    @Transactional(readOnly = true)
    public List<Map<String, Object>> monthly(int months) {
        int bounded = Math.min(24, Math.max(1, months));
        return jdbc.queryForList("""
                SELECT DATE_FORMAT(start_time, '%Y-%m') AS month,
                       COUNT(*) AS rentals,
                       SUM(CASE WHEN status='COMPLETED' THEN 1 ELSE 0 END) AS completed,
                       COALESCE(SUM(CASE WHEN status='COMPLETED' THEN final_cost ELSE 0 END),0) AS revenue
                FROM rentals
                WHERE start_time >= DATE_SUB(CURRENT_DATE(), INTERVAL ? MONTH)
                GROUP BY DATE_FORMAT(start_time, '%Y-%m') ORDER BY month
                """, bounded);
    }
    /**
     * Damage complaints per station, from the numbers the browser measured on the
     * customer's photos. A station with several complaints and a rising worst
     * percentage is a place to look at, not just a row in the maintenance list.
     */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> crackByStation() {
        if (!CrackMeasureSchema.ready) return List.of();
        return jdbc.queryForList("""
                SELECT s.id AS station_id, s.name, s.city,
                       COUNT(m.id) AS complaint_count,
                       SUM(CASE WHEN m.status IN ('OPEN','ASSIGNED','IN_PROGRESS') THEN 1 ELSE 0 END) AS open_count,
                       MAX(m.crack_percent) AS worst_percent,
                       ROUND(AVG(m.crack_percent), 2) AS average_percent,
                       MAX(m.created_at) AS last_complaint
                FROM maintenance_requests m JOIN stations s ON s.id = m.station_id
                WHERE m.crack_percent IS NOT NULL
                GROUP BY s.id, s.name, s.city
                ORDER BY complaint_count DESC, worst_percent DESC, s.name
                LIMIT 100
                """);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> stationUsage() {
        return jdbc.queryForList("""
                SELECT s.id, s.name, s.city, COUNT(r.id) AS rental_count,
                       COALESCE(SUM(CASE WHEN r.status='COMPLETED' THEN r.final_cost ELSE 0 END),0) AS revenue
                FROM stations s LEFT JOIN rentals r ON r.pickup_station_id=s.id
                GROUP BY s.id, s.name, s.city ORDER BY rental_count DESC, s.name LIMIT 100
                """);
    }
}
