package com.powerbank.ds;

import datastructure.models.RentalRecord;
import datastructure.sorting.Sorting;
import datastructure.stack.ArrayStack;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import com.powerbank.feature.rental.domain.RentalService;
import datastructure.models.RentalRecord;
import datastructure.sorting.Sorting;
import datastructure.stack.ArrayStack;

/**
 * The history the customer reads: newest rental first, whatever order the
 * database handed the rows back in.
 */
class RentalOrderTest {

    private static RentalRecord record(long id, String start, String end) {
        return new RentalRecord(id, 7, 100 + id, 1, 2, start, end, 10.0);
    }

    /** The same steps RentalService.history runs: merge sort, then a stack pop. */
    private static long[] shown(RentalRecord[] rows) {
        RentalRecord[] ordered = rows.clone();
        Sorting.sortRentalsByDate(ordered);
        ArrayStack<RentalRecord> newestFirst = new ArrayStack<>(Math.max(1, ordered.length));
        for (RentalRecord row : ordered) newestFirst.push(row);
        long[] ids = new long[ordered.length];
        int at = 0;
        while (!newestFirst.isEmpty()) ids[at++] = newestFirst.pop().getId();
        return ids;
    }

    @Test
    void theNewestRentalComesFirstWhenTheRowsArriveNewestFirst() {
        long[] ids = shown(new RentalRecord[] {
                record(3, "2026-12-20T10:00:00Z", "2026-12-20T11:00:00Z"),
                record(2, "2026-12-19T10:00:00Z", "2026-12-19T11:00:00Z"),
                record(1, "2026-12-18T10:00:00Z", "2026-12-18T11:00:00Z")});
        assertEquals(3, ids[0]);
        assertEquals(2, ids[1]);
        assertEquals(1, ids[2]);
    }

    @Test
    void theNewestRentalComesFirstWhenTheRowsArriveOldestFirst() {
        long[] ids = shown(new RentalRecord[] {
                record(1, "2026-12-18T10:00:00Z", "2026-12-18T11:00:00Z"),
                record(2, "2026-12-19T10:00:00Z", "2026-12-19T11:00:00Z"),
                record(3, "2026-12-20T10:00:00Z", "2026-12-20T11:00:00Z")});
        assertEquals(3, ids[0]);
        assertEquals(2, ids[1]);
        assertEquals(1, ids[2]);
    }

    @Test
    void aRowWithFractionalSecondsStillSortsByItsTime() {
        long[] ids = shown(new RentalRecord[] {
                record(1, "2026-12-18T10:00:00.123456Z", "2026-12-18T11:00:00Z"),
                record(2, "2026-12-20T09:00:00Z", "2026-12-20T10:00:00Z"),
                record(3, "2026-12-19T10:00:00.5Z", "2026-12-19T11:00:00Z")});
        assertEquals(2, ids[0]);
        assertEquals(3, ids[1]);
        assertEquals(1, ids[2]);
    }

    @Test
    void rowsWithTheSameStartStillHaveOneFixedOrder() {
        long[] ids = shown(new RentalRecord[] {
                record(5, "2026-12-20T10:00:00Z", "2026-12-20T11:00:00Z"),
                record(9, "2026-12-20T10:00:00Z", "2026-12-20T11:00:00Z"),
                record(7, "2026-12-20T10:00:00Z", "2026-12-20T11:00:00Z")});
        assertEquals(9, ids[0]);
        assertEquals(7, ids[1]);
        assertEquals(5, ids[2]);
    }
}
