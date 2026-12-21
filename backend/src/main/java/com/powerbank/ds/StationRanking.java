package com.powerbank.ds;

import java.util.ArrayList;
import java.util.List;

import com.powerbank.feature.station.presentation.StationResponse;

import datastructure.hashtable.HashTable;
import datastructure.models.Station;
import datastructure.sorting.Sorting;

/**
 * Uses the course's own sorting class (datastructure.sorting.Sorting) to order stations by available units.
 * The Data Structures Station model uses long IDs, matching the database's BIGINT keys.
 */
public final class StationRanking {

    private StationRanking() {}

    /** Returns the same stations, most available first. Ties keep their original order. */
    public static List<StationResponse> byAvailability(List<StationResponse> stations) {
        Station[] array = new Station[stations.size()];
        HashTable<Long, StationResponse> byId = new HashTable<>();

        for (int i = 0; i < stations.size(); i++) {
            StationResponse s = stations.get(i);
            long id = s.id();
            byId.put(id, s);
            array[i] = new Station(id, s.name(), s.totalCapacity(),
                    (int) s.availableCount(), "ACTIVE".equals(s.status()), 0.0);
        }

        Sorting.sortStationsByAvailability(array);

        List<StationResponse> ranked = new ArrayList<>(array.length);
        for (Station st : array) {
            ranked.add(byId.get(st.getId()));
        }
        return ranked;
    }
}
