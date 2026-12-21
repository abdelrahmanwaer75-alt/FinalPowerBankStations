package com.powerbank.feature.admin.domain;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.powerbank.feature.station.presentation.AddPowerBanksRequest;
import com.powerbank.feature.station.presentation.StationResponse;
import com.powerbank.feature.station.presentation.StationUpsertRequest;
import com.powerbank.feature.station.data.PowerBank;
import com.powerbank.feature.station.data.PowerBankStatus;
import com.powerbank.feature.station.data.Station;
import com.powerbank.feature.station.data.StationStatus;
import com.powerbank.exception.ApiException;
import com.powerbank.feature.station.data.PowerBankRepository;
import com.powerbank.feature.station.data.StationRepository;

import datastructure.hashtable.HashTable;
import com.powerbank.feature.reservation.domain.WaitingListService;

import static com.powerbank.feature.returnflow.domain.ReturnService.DOCKED;

@Service
@Transactional
public class AdminStationService {

    private final StationRepository stations;
    private final PowerBankRepository powerBanks;
    private final WaitingListService waitingList;
    private final org.springframework.jdbc.core.JdbcTemplate jdbc;

    public AdminStationService(StationRepository stations, PowerBankRepository powerBanks,
                               WaitingListService waitingList,
                               org.springframework.jdbc.core.JdbcTemplate jdbc) {
        this.stations = stations;
        this.powerBanks = powerBanks;
        this.waitingList = waitingList;
        this.jdbc = jdbc;
    }

    /**
     * Deletes a station and the PowerBanks inside it. Refused while anything is still using
     * the station: an open rental, an open reservation or a return waiting for review.
     * Rentals and returns that already happened keep their own copy of the station name.
     */
    public StationDeletion delete(long id) {
        Station station = stations.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "STATION_NOT_FOUND", "Station not found"));
        List<String> blockers = blockers(id);
        if (!blockers.isEmpty()) {
            throw new ApiException(HttpStatus.CONFLICT, "STATION_IN_USE",
                    "This station still has " + String.join(", ", blockers)
                            + ". Finish those first, then delete it.");
        }
        int units = powerBanks.findByStationId(id).size();
        powerBanks.deleteAll(powerBanks.findByStationId(id));
        stations.delete(station);
        return new StationDeletion(station.getId(), station.getName(), units, null);
    }

    /** Bulk delete: the same rule per station, and a line for each one either way. */
    public List<StationDeletion> deleteAll(List<Long> ids) {
        List<StationDeletion> results = new java.util.ArrayList<>();
        for (Long id : ids == null ? List.<Long>of() : ids) {
            try {
                results.add(delete(id));
            } catch (ApiException refused) {
                String name = stations.findById(id).map(Station::getName).orElse("Station " + id);
                results.add(new StationDeletion(id, name, 0, refused.getMessage()));
            }
        }
        return results;
    }

    List<String> blockers(long stationId) {
        List<String> found = new java.util.ArrayList<>();
        Integer rentals = jdbc.queryForObject(
                "SELECT COUNT(*) FROM rentals WHERE pickup_station_id = ? AND status = 'ACTIVE'",
                Integer.class, stationId);
        if (rentals != null && rentals > 0) found.add(rentals + " active rental(s)");
        Integer holds = jdbc.queryForObject(
                "SELECT COUNT(*) FROM reservations WHERE station_id = ? AND status IN ('PENDING','ACTIVE')",
                Integer.class, stationId);
        if (holds != null && holds > 0) found.add(holds + " open reservation(s)");
        Integer returns = jdbc.queryForObject(
                "SELECT COUNT(*) FROM returns WHERE return_station_id = ? "
                        + "AND status IN ('AWAITING_PHOTOS','PENDING_REVIEW','REQUIRES_MANUAL_REVIEW')",
                Integer.class, stationId);
        if (returns != null && returns > 0) found.add(returns + " return(s) waiting for review");
        return found;
    }

    /** What one delete did: the station, how many units went with it, and why it was skipped. */
    public record StationDeletion(Long id, String name, int units, String skippedBecause) {}

    @Transactional(readOnly = true)
    public List<StationResponse> all() {
        HashTable<Long, StockCounts> stock = new HashTable<>();
        for (Object[] row : powerBanks.countStationStockGrouped(PowerBankStatus.AVAILABLE, DOCKED)) {
            stock.put(((Number) row[0]).longValue(),
                    new StockCounts(((Number) row[1]).longValue(), ((Number) row[2]).longValue()));
        }
        return stations.findAll().stream()
                .map(s -> toResponse(s, stockOf(stock, s.getId())))
                .toList();
    }

    private static StockCounts stockOf(HashTable<Long, StockCounts> stock, Long stationId) {
        StockCounts counts = stock.get(stationId);
        return counts == null ? StockCounts.EMPTY : counts;
    }

    /** The areas the site plans routes for; a station outside them cannot be served. */
    // The network covers Egypt, so a station can be placed anywhere inside the country.
    private static final double[][] SERVED_AREAS = {
            {22.00, 24.70, 31.70, 36.90},   // Egypt
    };

    private static void requireServedArea(java.math.BigDecimal latitude, java.math.BigDecimal longitude) {
        double lat = latitude.doubleValue();
        double lon = longitude.doubleValue();
        for (double[] area : SERVED_AREAS) {
            if (lat >= area[0] && lat <= area[2] && lon >= area[1] && lon <= area[3]) {
                return;
            }
        }
        throw new ApiException(HttpStatus.BAD_REQUEST, "STATION_OUTSIDE_AREA",
                "These coordinates are outside the areas the site serves. Check the latitude and longitude.");
    }

    /** Writes both languages on the station; the plain columns follow the English side. */
    private static void applyLanguages(Station s, StationUpsertRequest req) {
        s.applyLocalized(req.nameAr(), req.nameEn(), req.addressAr(), req.addressEn(),
                req.cityAr(), req.cityEn(), req.descriptionAr(), req.descriptionEn());
    }

    public StationResponse create(StationUpsertRequest req) {
        requireServedArea(req.latitude(), req.longitude());
        Station s = new Station(req.name().trim(), req.address().trim(), req.city().trim(),
                req.latitude(), req.longitude(), req.totalCapacity(),
                req.openingHours(), req.contactPhone(), req.description());
        s.setStatus(parseStatus(req.status()));
        applyLanguages(s, req);
        stations.save(s);
        return toResponse(s, new StockCounts(0, 0));
    }

    public StationResponse update(long id, StationUpsertRequest req) {
        requireServedArea(req.latitude(), req.longitude());
        Station s = stations.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "STATION_NOT_FOUND", "Station not found"));
        long docked = powerBanks.countByStationIdAndStatus(id, PowerBankStatus.AVAILABLE)
                + powerBanks.countByStationIdAndStatus(id, PowerBankStatus.RESERVED)
                + powerBanks.countByStationIdAndStatus(id, PowerBankStatus.RETURNED_PENDING_REVIEW);
        if (req.totalCapacity() < docked) {
            throw new ApiException(HttpStatus.CONFLICT, "CAPACITY_BELOW_DOCKED",
                    "Capacity cannot be lower than the " + docked + " devices docked here");
        }
        s.apply(req.name().trim(), req.address().trim(), req.city().trim(),
                req.latitude(), req.longitude(), req.totalCapacity(),
                req.openingHours(), req.contactPhone(), req.description());
        s.setStatus(parseStatus(req.status()));
        applyLanguages(s, req);
        if (s.getStatus() == StationStatus.ACTIVE) {
            waitingList.promoteForAvailableStock(id,
                    (int) powerBanks.countByStationIdAndStatus(id, PowerBankStatus.AVAILABLE));
        }
        return toResponse(s, new StockCounts(
                powerBanks.countByStationIdAndStatus(id, PowerBankStatus.AVAILABLE),
                powerBanks.countDockedAt(id, DOCKED)));
    }

    /** Adds devices to a station. They start AVAILABLE and count against capacity. */
    public StationResponse addPowerBanks(long stationId, AddPowerBanksRequest req) {
        Station s = stations.findById(stationId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "STATION_NOT_FOUND", "Station not found"));
        // A station cannot hold more units than the capacity it advertises, or the
        // availability numbers on the customer pages stop meaning anything.
        long existing = powerBanks.countByStationId(stationId);
        if (existing + req.count() > s.getTotalCapacity()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CAPACITY_EXCEEDED",
                    "This station holds " + existing + " of " + s.getTotalCapacity()
                            + " units. Raise the capacity before adding more.");
        }
        for (int i = 0; i < req.count(); i++) {
            PowerBank bank = new PowerBank(
                    "PB-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase(), "PowerBank 10000mAh");
            bank.setStation(s);
            powerBanks.save(bank);
        }
        waitingList.promoteForAvailableStock(stationId, req.count());
        return toResponse(s, new StockCounts(
                powerBanks.countByStationIdAndStatus(stationId, PowerBankStatus.AVAILABLE),
                powerBanks.countDockedAt(stationId, DOCKED)));
    }

    private static StationStatus parseStatus(String value) {
        try {
            return StationStatus.valueOf(value);
        } catch (IllegalArgumentException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_STATUS", "Status must be ACTIVE or INACTIVE");
        }
    }

    private StationResponse toResponse(Station s, StockCounts stock) {
        int returnSlotsLeft = s.getStatus() == StationStatus.ACTIVE
                ? Math.max(0, s.getTotalCapacity() - (int) stock.docked())
                : 0;
        return new StationResponse(s.getId(), s.getName(), s.getAddress(), s.getCity(),
                s.getLatitude(), s.getLongitude(), s.getTotalCapacity(), stock.available(),
                s.getStatus().name(), s.getOpeningHours(), s.getContactPhone(), s.getDescription(),
                returnSlotsLeft,
                s.getNameAr(), s.getNameEn(), s.getAddressAr(), s.getAddressEn(),
                s.getCityAr(), s.getCityEn(), s.getDescriptionAr(), s.getDescriptionEn());
    }

    private record StockCounts(long available, long docked) {
        private static final StockCounts EMPTY = new StockCounts(0, 0);
    }
}
