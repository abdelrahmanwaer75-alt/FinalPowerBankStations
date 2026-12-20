package com.powerbank;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Starts the whole application against an in-memory database.
 *
 * This is the check the refactor needs: fifty-three new interfaces and a hundred
 * and four rewired injection points either wire up or they do not, and that shows
 * up here and nowhere else. It does not prove the MySQL DDL or the triggers.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class ContextAndEndpointsTest {

    @Autowired
    private TestRestTemplate http;

    @Test
    void theContextStartsAndThePublicEndpointsAnswer() {
        ResponseEntity<String> settings = http.getForEntity("/api/settings/public", String.class);
        assertEquals(200, settings.getStatusCode().value(), "settings/public should answer");
        assertNotNull(settings.getBody());
        assertTrue(settings.getBody().contains("default_search_radius_km") || settings.getBody().contains("map_center"),
                "settings/public should carry the settings payload");

        // An empty database has no active pricing plan, so this one may answer 503:
        // that is a data state, not a wiring failure. What matters is that it answers.
        int pricing = http.getForEntity("/api/pricing/active", String.class).getStatusCode().value();
        assertTrue(pricing == 200 || pricing == 503, "pricing/active should answer, got " + pricing);
        assertEquals(200, http.getForEntity("/api/stations/nearby?lat=31.2&lng=29.9&radiusKm=5", String.class)
                .getStatusCode().value());
    }

    @Test
    void everyPublicAndGuardedEndpointStillAnswers() {
        // The same ten probes the live smoke script runs, against the in-memory
        // database. A 200 is a real answer; 400/403 are the guards doing their job;
        // anything 5xx means the wiring broke.
        String[][] probes = {
                {"/api/settings/public", "200"},
                {"/api/pricing/active", "200,503"},
                {"/api/stations/nearby?lat=31.2&lng=29.9&radiusKm=5", "200"},
                {"/api/stations/1", "200,404"},
                {"/api/stations/1/availability", "200,404"},
                {"/api/customers/me", "401,403"},
                {"/api/notifications/unread-count", "401,403"},
                {"/api/reservations/active", "401,403"},
                {"/api/wallet/entries", "401,403"},
                {"/api/returns/1", "401,403"},
        };
        int answered = 0;
        StringBuilder report = new StringBuilder("\nendpoint -> status\n");
        for (String[] probe : probes) {
            int status = http.getForEntity(probe[0], String.class).getStatusCode().value();
            report.append("  ").append(probe[0]).append(" -> ").append(status).append('\n');
            assertTrue(java.util.Arrays.asList(probe[1].split(",")).contains(String.valueOf(status)),
                    probe[0] + " answered " + status + ", expected one of " + probe[1]);
            answered++;
        }
        System.out.println(report);
        assertEquals(probes.length, answered);
    }

    @Test
    void theProtectedEndpointsStillRefuseAnonymousCallers() {
        int status = http.getForEntity("/api/customers/me", String.class).getStatusCode().value();
        assertTrue(status == 401 || status == 403, "anonymous callers must be refused, got " + status);
    }
}
