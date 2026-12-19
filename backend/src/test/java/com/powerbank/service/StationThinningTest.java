package com.powerbank.service;

import com.powerbank.admin.StationThinningService;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** The cut's arithmetic, with no database involved. */
class StationThinningTest {

    private static List<StationThinningService.Row> rows(int cairo, int giza, int aswan) {
        List<StationThinningService.Row> rows = new ArrayList<>();
        long id = 1;
        for (int i = 0; i < cairo; i++) rows.add(new StationThinningService.Row(id++, "Cairo", true));
        for (int i = 0; i < giza; i++) rows.add(new StationThinningService.Row(id++, "Giza", true));
        for (int i = 0; i < aswan; i++) rows.add(new StationThinningService.Row(id++, "Aswan", true));
        return rows;
    }

    @Test
    void landsExactlyOnTheTarget() {
        var cut = StationThinningService.allocate(rows(159, 84, 15), Set.of(), 129);
        assertEquals(129, cut.keepIds().size());
        assertEquals(258 - 129, cut.dropIds().size());
    }

    @Test
    void keepsEveryCityInProportion() {
        var cut = StationThinningService.allocate(rows(159, 84, 15), Set.of(), 129);
        Map<String, Integer> after = cut.afterByCity();
        assertTrue(after.getOrDefault("Cairo", 0) > after.getOrDefault("Giza", 0),
                "Cairo should keep more than Giza: " + after);
        assertTrue(after.getOrDefault("Giza", 0) > after.getOrDefault("Aswan", 0),
                "Giza should keep more than Aswan: " + after);
        assertTrue(after.getOrDefault("Aswan", 0) >= 1, "Aswan must keep at least one station");
    }

    @Test
    void neverRemovesAProtectedStation() {
        Set<Long> protectedIds = new HashSet<>(Set.of(1L, 2L, 100L, 258L));
        var cut = StationThinningService.allocate(rows(159, 84, 15), protectedIds, 20);
        for (Long id : protectedIds) {
            assertTrue(cut.keepIds().contains(id), "protected station " + id + " was removed");
            assertFalse(cut.dropIds().contains(id));
        }
        assertEquals(4, cut.protectedCount());
    }

    @Test
    void handEnteredStationsAreKeptEvenWhenNotInTheProtectedSet() {
        List<StationThinningService.Row> rows = new ArrayList<>(rows(10, 0, 0));
        rows.add(new StationThinningService.Row(999L, "Cairo", false));
        var cut = StationThinningService.allocate(rows, Set.of(), 5);
        assertTrue(cut.keepIds().contains(999L));
        assertEquals(5, cut.keepIds().size());
    }

    @Test
    void stopsWhenProtectedStationsAloneExceedTheTarget() {
        Set<Long> protectedIds = new HashSet<>(List.of(1L, 2L, 3L, 4L, 5L, 6L));
        var error = assertThrows(RuntimeException.class,
                () -> StationThinningService.allocate(rows(10, 0, 0), protectedIds, 4));
        assertTrue(error.getMessage().contains("6"), "the message should say the real floor: " + error.getMessage());
    }

    @Test
    void removingNothingWhenAlreadyUnderTheTarget() {
        var cut = StationThinningService.allocate(rows(10, 5, 2), Set.of(), 500);
        assertTrue(cut.dropIds().isEmpty());
        assertEquals(17, cut.keepIds().size());
    }

    @Test
    void picksSpreadThroughTheCityNotABlockAtTheStart() {
        var cut = StationThinningService.allocate(rows(20, 0, 0), Set.of(), 4);
        assertEquals(4, cut.keepIds().size());
        // ids 1..20, four kept: the first and the last should both survive a spread sample.
        assertTrue(cut.keepIds().get(0) <= 6, "first kept id " + cut.keepIds().get(0));
        assertTrue(cut.keepIds().get(3) >= 15, "last kept id " + cut.keepIds().get(3));
    }
}
