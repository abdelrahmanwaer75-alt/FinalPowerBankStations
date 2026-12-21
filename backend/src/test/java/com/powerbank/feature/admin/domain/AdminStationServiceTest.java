package com.powerbank.feature.admin.domain;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A station is only deleted when nothing is using it. These checks read the real
 * tables, so a station with a live rental, a live reservation or a return waiting
 * for review is refused and the reason names what is holding it.
 */
class AdminStationServiceTest {

    private JdbcTemplate jdbc;
    private AdminStationService service;

    @BeforeEach
    void setUp() {
        SingleConnectionDataSource source = new SingleConnectionDataSource(
                "jdbc:h2:mem:stations;MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "", true);
        jdbc = new JdbcTemplate(source);
        jdbc.execute("DROP ALL OBJECTS");
        jdbc.execute("CREATE TABLE rentals (id BIGINT PRIMARY KEY, pickup_station_id BIGINT, status VARCHAR(20))");
        jdbc.execute("CREATE TABLE reservations (id BIGINT PRIMARY KEY, station_id BIGINT, status VARCHAR(20))");
        jdbc.execute("CREATE TABLE returns (id BIGINT PRIMARY KEY, return_station_id BIGINT, status VARCHAR(30))");
        // Only the blocker check is exercised here, so the repositories stay unused.
        service = new AdminStationService(null, null, null, jdbc);
    }

    @Test
    void anIdleStationHasNothingBlockingIt() {
        assertTrue(service.blockers(1L).isEmpty());
    }

    @Test
    void aLiveRentalBlocksTheDelete() {
        jdbc.update("INSERT INTO rentals VALUES (10, 1, 'ACTIVE')");
        List<String> blockers = service.blockers(1L);
        assertEquals(1, blockers.size());
        assertTrue(blockers.get(0).contains("active rental"), blockers.get(0));
    }

    @Test
    void aFinishedRentalDoesNotBlockIt() {
        jdbc.update("INSERT INTO rentals VALUES (11, 1, 'COMPLETED')");
        assertTrue(service.blockers(1L).isEmpty());
    }

    @Test
    void anOpenReservationAndAReturnWaitingForReviewBothBlockIt() {
        jdbc.update("INSERT INTO reservations VALUES (20, 1, 'PENDING')");
        jdbc.update("INSERT INTO returns VALUES (30, 1, 'AWAITING_PHOTOS')");
        List<String> blockers = service.blockers(1L);
        assertEquals(2, blockers.size());
        assertTrue(blockers.get(0).contains("open reservation"), blockers.get(0));
        assertTrue(blockers.get(1).contains("waiting for review"), blockers.get(1));
    }
}
