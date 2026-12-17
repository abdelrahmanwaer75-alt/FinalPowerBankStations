package com.powerbank.admin;

import com.powerbank.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

@Service
public class SettingsService {
    private static final Map<String, String> DEFAULTS = Map.of(
            "support_email", "", "support_phone", "", "default_city", "Cairo",
            "map_center_latitude", "30.0444", "map_center_longitude", "31.2357",
            "default_search_radius_km", "5");
    private static final Set<String> KEYS = DEFAULTS.keySet();
    private final JdbcTemplate jdbc;
    public SettingsService(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    @Transactional(readOnly = true)
    public Map<String, String> publicSettings() { return read(); }
    @Transactional(readOnly = true)
    public Map<String, String> read() {
        Map<String, String> result = new LinkedHashMap<>(DEFAULTS);
        jdbc.query("SELECT setting_key, setting_value FROM system_settings", rs -> {
            String key = rs.getString(1);
            if (KEYS.contains(key)) result.put(key, rs.getString(2));
        });
        return result;
    }
    @Transactional
    public Map<String, String> update(long actorId, Map<String, String> values) {
        values.forEach((key, raw) -> {
            if (!KEYS.contains(key)) throw new ApiException(HttpStatus.BAD_REQUEST, "SETTING_NOT_ALLOWED", "This setting cannot be changed");
            String value = raw == null ? "" : raw.trim();
            if (value.length() > 500) throw new ApiException(HttpStatus.BAD_REQUEST, "SETTING_TOO_LONG", "Setting value is too long");
            if (key.equals("support_email") && !value.isBlank() && !value.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$"))
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_SETTING", "Enter a valid support email");
            if (key.equals("map_center_latitude")) decimalRange(value, -90, 90);
            if (key.equals("map_center_longitude")) decimalRange(value, -180, 180);
            if (key.equals("default_search_radius_km")) decimalRange(value, 1, 100);
            jdbc.update("""
                    INSERT INTO system_settings(setting_key, setting_value, updated_by)
                    VALUES (?, ?, ?)
                    ON DUPLICATE KEY UPDATE setting_value=VALUES(setting_value), updated_by=VALUES(updated_by), updated_at=CURRENT_TIMESTAMP
                    """, key, value, actorId);
        });
        return read();
    }
    private static void decimalRange(String value, double min, double max) {
        try {
            double number = Double.parseDouble(value);
            if (!Double.isFinite(number) || number < min || number > max) throw new NumberFormatException();
        } catch (NumberFormatException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_SETTING", "A numeric setting is outside its allowed range");
        }
    }
}
