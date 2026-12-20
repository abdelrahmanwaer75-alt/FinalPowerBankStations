package com.powerbank.admin;

import com.powerbank.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Cuts the demo network down to a target number of stations without breaking a
 * single live record.
 *
 * A station is protected, and therefore always kept, when someone built it by
 * hand or when anything in the system points at it: a rental, a reservation, a
 * waitlist entry, a return, or a power bank that is not simply sitting
 * available. Everything else is a demo row, and those are thinned evenly across
 * the cities so the country stays covered instead of Cairo keeping everything.
 *
 * Preview first, apply second, and the apply runs in one transaction: either the
 * whole cut lands or nothing does.
 */
@Service
public class StationThinningService implements IStationThinningService {

    private final JdbcTemplate jdbc;

    public StationThinningService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** One station as the cut sees it: where it is, and whether a person made it. */
    public record Row(long id, String city, boolean seeded) {}

    /** The cut itself: what stays, what goes, and the count per city on both sides. */
    public record Cut(List<Long> keepIds, List<Long> dropIds,
                      Map<String, Integer> beforeByCity, Map<String, Integer> afterByCity,
                      int protectedCount, int totalBefore) {}

    /**
     * The allocation on its own, with no database in the way, so the arithmetic
     * can be tested directly: protected rows always stay, the rest are spread
     * over the cities in proportion to what each city has now, and the kept
     * count lands exactly on the target when there is room for it.
     */
    public static Cut allocate(List<Row> rows, Set<Long> protectedIds, int target) {
        if (target <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "BAD_TARGET", "The target must be a positive number.");
        }
        List<Row> sorted = new ArrayList<>(rows);
        sorted.sort(Comparator.comparingLong(Row::id));

        Map<String, Integer> beforeByCity = new LinkedHashMap<>();
        for (Row row : sorted) {
            beforeByCity.merge(cityOf(row), 1, Integer::sum);
        }

        List<Long> keep = new ArrayList<>();
        List<Long> drop = new ArrayList<>();
        Map<String, List<Row>> openByCity = new LinkedHashMap<>();
        int protectedCount = 0;
        for (Row row : sorted) {
            if (protectedIds.contains(row.id()) || !row.seeded()) {
                keep.add(row.id());
                protectedCount++;
            } else {
                openByCity.computeIfAbsent(cityOf(row), key -> new ArrayList<>()).add(row);
            }
        }
        int budget = target - keep.size();
        if (budget < 0) {
            throw new ApiException(HttpStatus.CONFLICT, "TARGET_BELOW_PROTECTED",
                    "Only " + keep.size() + " stations are protected by live records or hand entry, so the cut "
                            + "cannot go below that. Pick a target of " + keep.size() + " or more.");
        }

        int open = openByCity.values().stream().mapToInt(List::size).sum();
        if (open <= budget) {
            // Room for everything that is left: nothing else needs to go.
            openByCity.values().forEach(list -> list.forEach(row -> keep.add(row.id())));
        } else {
            Map<String, Integer> quota = apportion(openByCity, budget, open);
            for (Map.Entry<String, List<Row>> entry : openByCity.entrySet()) {
                List<Row> cityRows = entry.getValue();
                int want = quota.getOrDefault(entry.getKey(), 0);
                Set<Long> picked = evenlySpaced(cityRows, want);
                for (Row row : cityRows) {
                    if (picked.contains(row.id())) keep.add(row.id());
                    else drop.add(row.id());
                }
            }
        }

        Map<String, Integer> afterByCity = new LinkedHashMap<>();
        Set<Long> keepSet = new HashSet<>(keep);
        for (Row row : sorted) {
            if (keepSet.contains(row.id())) afterByCity.merge(cityOf(row), 1, Integer::sum);
        }
        keep.sort(Long::compareTo);
        drop.sort(Long::compareTo);
        return new Cut(keep, drop, beforeByCity, afterByCity, protectedCount, sorted.size());
    }

    /** Largest remainder, so the parts add up to the budget exactly. */
    private static Map<String, Integer> apportion(Map<String, List<Row>> byCity, int budget, int open) {
        Map<String, Integer> quota = new LinkedHashMap<>();
        Map<String, Double> remainder = new HashMap<>();
        int given = 0;
        for (Map.Entry<String, List<Row>> entry : byCity.entrySet()) {
            double exact = (double) entry.getValue().size() * budget / open;
            int whole = (int) Math.floor(exact);
            quota.put(entry.getKey(), whole);
            remainder.put(entry.getKey(), exact - whole);
            given += whole;
        }
        List<String> order = new ArrayList<>(byCity.keySet());
        order.sort(Comparator.comparingDouble((String city) -> remainder.getOrDefault(city, 0d)).reversed()
                .thenComparing(Comparator.naturalOrder()));
        int left = budget - given;
        for (int i = 0; i < left && i < order.size(); i++) {
            quota.merge(order.get(i), 1, Integer::sum);
        }
        return quota;
    }

    /** Keeps stations spread through the city instead of a block at the start. */
    private static Set<Long> evenlySpaced(List<Row> rows, int want) {
        Set<Long> picked = new HashSet<>();
        if (want <= 0) return picked;
        if (want >= rows.size()) {
            rows.forEach(row -> picked.add(row.id()));
            return picked;
        }
        for (int i = 0; i < want; i++) {
            int index = (int) Math.floor((double) i * rows.size() / want);
            picked.add(rows.get(Math.min(index, rows.size() - 1)).id());
        }
        return picked;
    }

    private static String cityOf(Row row) {
        return row.city() == null || row.city().isBlank() ? "—" : row.city();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> preview(int target) {
        Cut cut = plan(target);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("target", target);
        out.put("stationsBefore", cut.totalBefore());
        out.put("protectedStations", cut.protectedCount());
        out.put("stationsToRemove", cut.dropIds().size());
        out.put("stationsAfter", cut.keepIds().size());
        out.put("powerBanksToRemove", countUnits(cut.dropIds()));
        out.put("beforeByCity", cut.beforeByCity());
        out.put("afterByCity", cut.afterByCity());
        out.put("applied", false);
        return out;
    }

    @Transactional
    public Map<String, Object> apply(int target) {
        Cut cut = plan(target);
        if (cut.dropIds().isEmpty()) {
            Map<String, Object> out = preview(target);
            out.put("applied", false);
            out.put("reason", "Nothing to remove: the network is already at or under the target.");
            return out;
        }
        int units = removeInBatches(cut.dropIds());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("applied", true);
        out.put("stationsBefore", cut.totalBefore());
        out.put("protectedStations", cut.protectedCount());
        out.put("stationsRemoved", cut.dropIds().size());
        out.put("powerBanksRemoved", units);
        out.put("stationsAfter", count("SELECT COUNT(*) FROM stations"));
        out.put("powerBanksAfter", count("SELECT COUNT(*) FROM powerbanks"));
        out.put("beforeByCity", cut.beforeByCity());
        out.put("afterByCity", cut.afterByCity());
        return out;
    }

    private int removeInBatches(List<Long> ids) {
        int units = 0;
        for (int from = 0; from < ids.size(); from += 500) {
            List<Long> batch = ids.subList(from, Math.min(from + 500, ids.size()));
            String placeholders = String.join(",", java.util.Collections.nCopies(batch.size(), "?"));
            Object[] args = batch.toArray();
            // A unit can go when nothing points at it and it was never used. The row the
            // database writes when a unit is created is not a record of use, so it goes
            // with the unit; the history foreign key would otherwise refuse the delete
            // and the station would be dropped with its units still hanging off it.
            List<Long> removable = jdbc.queryForList(
                    "SELECT p.id FROM powerbanks p WHERE p.station_id IN (" + placeholders + ") "
                            + "AND NOT EXISTS (SELECT 1 FROM powerbank_status_history h "
                            + "WHERE h.powerbank_id = p.id AND h.old_status IS NOT NULL) "
                            + "AND NOT EXISTS (SELECT 1 FROM rentals r WHERE r.powerbank_id = p.id) "
                            + "AND NOT EXISTS (SELECT 1 FROM reservations s WHERE s.powerbank_id = p.id) "
                            + "AND NOT EXISTS (SELECT 1 FROM maintenance_requests m WHERE m.powerbank_id = p.id)",
                    Long.class, args);
            for (int at = 0; at < removable.size(); at += 500) {
                List<Long> chunk = removable.subList(at, Math.min(at + 500, removable.size()));
                String unitPlaceholders = String.join(",", java.util.Collections.nCopies(chunk.size(), "?"));
                Object[] unitArgs = chunk.toArray();
                jdbc.update("DELETE FROM powerbank_status_history WHERE powerbank_id IN (" + unitPlaceholders + ")",
                        unitArgs);
                jdbc.update("DELETE FROM powerbanks WHERE id IN (" + unitPlaceholders + ")", unitArgs);
            }
            units += removable.size();
            // Belt and braces: a station that still holds a unit stays, even if the
            // protection above missed a table, so no unit is left without a station.
            jdbc.update("DELETE FROM stations WHERE id IN (" + placeholders + ") "
                    + "AND NOT EXISTS (SELECT 1 FROM powerbanks p WHERE p.station_id = stations.id)", args);
        }
        return units;
    }

    private Cut plan(int target) {
        List<Row> rows = jdbc.query(
                "SELECT id, city, seed_key FROM stations ORDER BY id",
                (rs, i) -> new Row(rs.getLong("id"), rs.getString("city"), rs.getString("seed_key") != null));
        Set<Long> protectedIds = new HashSet<>();
        // Every table that points at a station, or at a power bank in one, holds
        // a foreign key that refuses the delete. Protecting only the obvious ones
        // left the cut failing half way through with a constraint error.
        protectedIds.addAll(ids("SELECT DISTINCT pickup_station_id FROM rentals"));
        protectedIds.addAll(ids("SELECT DISTINCT station_id FROM reservations"));
        protectedIds.addAll(ids("SELECT DISTINCT station_id FROM waiting_list"));
        protectedIds.addAll(ids("SELECT DISTINCT return_station_id FROM returns WHERE return_station_id IS NOT NULL"));
        protectedIds.addAll(ids("SELECT DISTINCT station_id FROM maintenance_requests WHERE station_id IS NOT NULL"));
        protectedIds.addAll(ids("SELECT DISTINCT source_station_id FROM inventory_transfers WHERE source_station_id IS NOT NULL"));
        protectedIds.addAll(ids("SELECT DISTINCT destination_station_id FROM inventory_transfers WHERE destination_station_id IS NOT NULL"));
        protectedIds.addAll(ids("SELECT DISTINCT station_id FROM powerbanks WHERE station_id IS NOT NULL AND status <> 'AVAILABLE'"));
        // A power bank that any record points at cannot be deleted, so its station
        // stays as well, even when the unit itself is sitting available. A change of
        // status counts as use; the row written when the unit was created does not,
        // otherwise every station that ever held a unit would be protected and the
        // cut could never remove anything.
        protectedIds.addAll(ids("SELECT DISTINCT p.station_id FROM powerbanks p "
                + "WHERE p.station_id IS NOT NULL AND EXISTS "
                + "(SELECT 1 FROM powerbank_status_history h "
                + "WHERE h.powerbank_id = p.id AND h.old_status IS NOT NULL)"));
        protectedIds.addAll(ids("SELECT DISTINCT p.station_id FROM powerbanks p "
                + "WHERE p.station_id IS NOT NULL AND EXISTS "
                + "(SELECT 1 FROM rentals r WHERE r.powerbank_id = p.id)"));
        protectedIds.addAll(ids("SELECT DISTINCT p.station_id FROM powerbanks p "
                + "WHERE p.station_id IS NOT NULL AND EXISTS "
                + "(SELECT 1 FROM reservations s WHERE s.powerbank_id = p.id)"));
        protectedIds.addAll(ids("SELECT DISTINCT p.station_id FROM powerbanks p "
                + "WHERE p.station_id IS NOT NULL AND EXISTS "
                + "(SELECT 1 FROM maintenance_requests m WHERE m.powerbank_id = p.id)"));
        protectedIds.remove(null);
        return allocate(rows, protectedIds, target);
    }

    private List<Long> ids(String sql) {
        try {
            return jdbc.queryForList(sql, Long.class);
        } catch (RuntimeException missingTable) {
            // A deployment without that table has nothing to protect in it.
            return List.of();
        }
    }

    private int countUnits(List<Long> stationIds) {
        int total = 0;
        for (int from = 0; from < stationIds.size(); from += 500) {
            List<Long> batch = stationIds.subList(from, Math.min(from + 500, stationIds.size()));
            String placeholders = String.join(",", java.util.Collections.nCopies(batch.size(), "?"));
            Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM powerbanks WHERE station_id IN ("
                    + placeholders + ")", Integer.class, batch.toArray());
            total += n == null ? 0 : n;
        }
        return total;
    }

    private int count(String sql) {
        Integer n = jdbc.queryForObject(sql, Integer.class);
        return n == null ? 0 : n;
    }
}
