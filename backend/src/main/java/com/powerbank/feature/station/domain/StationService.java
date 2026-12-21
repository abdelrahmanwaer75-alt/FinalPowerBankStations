package com.powerbank.feature.station.domain;

import com.powerbank.feature.station.presentation.AvailabilityResponse;
import com.powerbank.feature.station.presentation.StationResponse;
import com.powerbank.feature.station.data.PowerBankStatus;
import com.powerbank.feature.station.data.Station;
import com.powerbank.feature.station.data.StationStatus;
import com.powerbank.exception.ApiException;
import com.powerbank.feature.station.data.PowerBankRepository;
import com.powerbank.feature.station.data.StationRepository;

import datastructure.hashtable.HashTable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.powerbank.feature.returnflow.domain.ReturnService.DOCKED;

@Service
@Transactional(readOnly = true)
public class StationService {

    private final StationRepository stations;
    private final PowerBankRepository powerBanks;

    public StationService(StationRepository stations, PowerBankRepository powerBanks) {
        this.stations = stations;
        this.powerBanks = powerBanks;
    }

    /** Active stations. Availability comes from one grouped query, not one query per station. */
    public List<StationResponse> listActive() {
        HashTable<Long, StockCounts> stock = stockByStation();
        List<StationResponse> list = stations.findByStatus(StationStatus.ACTIVE).stream()
                .map(s -> toResponse(s, stockOf(stock, s.getId())))
                .toList();
        // Most available units first, using the course's sorting code (see com.powerbank.ds.StationRanking).
        return com.powerbank.ds.StationRanking.byAvailability(list);
    }

    public List<StationResponse> nearby(double lat, double lng, double radiusKm) {
        HashTable<Long, StockCounts> stock = stockByStation();
        return stations.findByStatus(StationStatus.ACTIVE).stream()
                .filter(s -> distanceKm(lat, lng, s.getLatitude().doubleValue(), s.getLongitude().doubleValue()) <= radiusKm)
                .sorted(Comparator.comparingDouble(s ->
                        distanceKm(lat, lng, s.getLatitude().doubleValue(), s.getLongitude().doubleValue())))
                .map(s -> toResponse(s, stockOf(stock, s.getId())))
                .toList();
    }

    public StationResponse getActive(Long id) {
        Station s = activeOrNotFound(id);
        long available = powerBanks.countByStationIdAndStatus(id, PowerBankStatus.AVAILABLE);
        long docked = powerBanks.countDockedAt(id, DOCKED);
        return toResponse(s, new StockCounts(available, docked));
    }

    public AvailabilityResponse availability(Long id) {
        Station s = activeOrNotFound(id);
        long available = powerBanks.countByStationIdAndStatus(id, PowerBankStatus.AVAILABLE);
        long rented = powerBanks.countByStationIdAndStatus(id, PowerBankStatus.RENTED);
        long docked = powerBanks.countDockedAt(id, DOCKED);
        long slotsLeft = Math.max(0, s.getTotalCapacity() - docked);
        return new AvailabilityResponse(id, s.getTotalCapacity(), available, rented, slotsLeft);
    }

    private static StockCounts stockOf(HashTable<Long, StockCounts> stock, Long stationId) {
        StockCounts counts = stock.get(stationId);
        return counts == null ? StockCounts.EMPTY : counts;
    }

    private Station activeOrNotFound(Long id) {
        return stations.findById(id)
                .filter(st -> st.getStatus() == StationStatus.ACTIVE)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "STATION_NOT_FOUND", "Station not found"));
    }

    /** Station id to its stock counters, held in the hand-written chaining hash table. */
    private HashTable<Long, StockCounts> stockByStation() {
        HashTable<Long, StockCounts> counts = new HashTable<>();
        for (Object[] row : powerBanks.countStationStockGrouped(PowerBankStatus.AVAILABLE, DOCKED)) {
            long stationId = ((Number) row[0]).longValue();
            counts.put(stationId, new StockCounts(((Number) row[1]).longValue(), ((Number) row[2]).longValue()));
        }
        return counts;
    }

    private static double distanceKm(double lat1, double lng1, double lat2, double lng2) {
        double r = 6371;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 2 * r * Math.asin(Math.sqrt(a));
    }

    private StationResponse toResponse(Station s, StockCounts stock) {
        return new StationResponse(
                s.getId(), s.getName(), s.getAddress(), s.getCity(),
                s.getLatitude(), s.getLongitude(), s.getTotalCapacity(), stock.available(),
                s.getStatus().name(), s.getOpeningHours(), s.getContactPhone(), s.getDescription(),
                Math.max(0, s.getTotalCapacity() - (int) stock.docked()),
                s.getNameAr(), s.getNameEn(), s.getAddressAr(), s.getAddressEn(),
                s.getCityAr(), s.getCityEn(), s.getDescriptionAr(), s.getDescriptionEn());
    }

    private record StockCounts(long available, long docked) {
        private static final StockCounts EMPTY = new StockCounts(0, 0);
    }
}
