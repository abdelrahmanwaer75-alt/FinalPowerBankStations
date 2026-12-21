package com.powerbank.ds;

import datastructure.bst.PowerBankBST;
import datastructure.linkedlist.StatusHistoryList;
import datastructure.models.PowerBank;
import datastructure.models.Reservation;
import datastructure.models.StatusHistory;
import datastructure.sorting.Sorting;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import datastructure.bst.PowerBankBST;
import datastructure.linkedlist.StatusHistoryList;
import datastructure.models.StatusHistory;
import datastructure.sorting.Sorting;

/** The four structure fixes: a deep tree, one history direction, dates over row order. */
class StructureOrderTest {

    @Test
    void theLowestAvailableUnitIsFoundOnADeepTreeWithoutRecursing() {
        PowerBankBST tree = new PowerBankBST();
        // 20000 units inserted in order make a tree that is a single long chain: the
        // recursive walk used to run one call per level.
        int total = 20000;
        for (int id = total; id >= 1; id--) {
            tree.insert(new PowerBank(id, "AVAILABLE", 5));
        }
        PowerBank found = tree.findAvailable(5);
        assertNotNull(found);
        assertEquals(1, found.getId());
    }

    @Test
    void theLowestAvailableUnitAtOneStationIsFoundOnADeepTree() {
        PowerBankBST tree = new PowerBankBST();
        for (int id = 5000; id >= 1; id--) {
            tree.insert(new PowerBank(id, id == 7 ? "AVAILABLE" : "UNAVAILABLE", 9));
        }
        PowerBank found = tree.findAvailable(9);
        assertNotNull(found);
        assertEquals(7, found.getId());
    }

    @Test
    void statusHistoryKeepsTimeOrderForInstantTimestamps() {
        StatusHistoryList list = new StatusHistoryList();
        // Inserted newest first, the way a descending query hands them over.
        list.insert(new StatusHistory(3, 11, "AVAILABLE", "RESERVED", "2026-12-20T12:00:00Z"));
        list.insert(new StatusHistory(2, 11, "RESERVED", "RENTED", "2026-12-20T10:00:00Z"));
        list.insert(new StatusHistory(1, 11, "RENTED", "AVAILABLE", "2026-12-20T09:00:00Z"));
        StatusHistory[] rows = list.searchByPowerBankId(11);
        assertEquals(1, rows[0].getEventId());
        assertEquals(2, rows[1].getEventId());
        assertEquals(3, rows[2].getEventId());
    }

    @Test
    void openHoldsSortByTheirDateNotByTheRowOrder() {
        Reservation[] rows = {
                new Reservation(30, 1, 5, -1, "2026-12-20T12:00:00Z", "PENDING"),
                new Reservation(10, 1, 5, -1, "2026-12-20T09:00:00Z", "PENDING"),
                new Reservation(20, 1, 5, -1, "2026-12-20T10:30:00Z", "PENDING")};
        Sorting.sortReservationsByDate(rows);
        assertEquals(10, rows[0].getId());
        assertEquals(20, rows[1].getId());
        assertEquals(30, rows[2].getId());
    }
}
