package com.powerbank.config;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * The old schema tied the SUPER_ADMIN role to one email address through two triggers.
 * The owner changed that address, and the triggers then refused every owner action.
 * Who the owner is belongs to the role link, not to an address, so the triggers go.
 */
@Component
public class StaffIdentitySchema {

    private static final Logger log = LoggerFactory.getLogger(StaffIdentitySchema.class);

    private final JdbcTemplate jdbc;

    public StaffIdentitySchema(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @PostConstruct
    void dropEmailBoundTriggers() {
        for (String trigger : new String[] {
                "trg_user_roles_super_admin_insert",
                "trg_user_roles_super_admin_update" }) {
            try {
                jdbc.execute("DROP TRIGGER IF EXISTS " + trigger);
            } catch (Exception e) {
                log.warn("Could not drop {}: {}", trigger, e.getMessage());
            }
        }
    }
}
