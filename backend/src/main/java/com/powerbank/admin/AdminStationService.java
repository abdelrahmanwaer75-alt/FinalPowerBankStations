package com.powerbank.admin;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.powerbank.dto.AddPowerBanksRequest;
import com.powerbank.dto.StationResponse;
import com.powerbank.dto.StationUpsertRequest;
import com.powerbank.entity.PowerBank;
import com.powerbank.entity.PowerBankStatus;
import com.powerbank.entity.Station;
import com.powerbank.entity.StationStatus;
import com.powerbank.exception.ApiException;
import com.powerbank.repository.PowerBankRepository;
import com.powerbank.repository.StationRepository;
import com.powerbank.service.WaitingListService;

import static com.powerbank.service.ReturnService.DOCKED;

@Service
@Transactional
public class AdminStationService {

    private final StationRepository stations;
    private final PowerBankRepository powerBanks;
    private final WaitingListService waitingList;

    public AdminStationService(StationRepository stations, PowerBankRepository powerBanks,
                               WaitingListService waitingList) {
        this.stations = stations;
        this.powerBanks = powerBanks;
        this.waitingList = waitingList;
    }

    @Transactional(readOnly = true)
    public List<StationResponse> all() {
        Map<Long, StockCounts> stock = new HashMap<>();
        for (Object[] row : powerBanks.countStationStockGrouped(PowerBankStatus.AVAILABLE, DOCKED)) {
            stock.put(((Number) row[0]).longValue(),
                    new StockCounts(((Number) row[1]).longValue(), ((Number) row[2]).longValue()));
        }
        return stations.findAll().stream()
                .map(s -> toResponse(s, stock.getOrDefault(s.getId(), StockCounts.EMPTY)))
                .toList();
    }

    /** The areas the site plans routes for; a station outside them cannot be served. */
    private static final double[][] SERVED_AREAS = {
            {29.85, 30.80, 30.25, 31.50},   // Cairo and Giza
            {31.00, 29.75, 31.40, 30.25},   // Alexandria
            {30.70, 28.85, 30.95, 29.10},   // Alamein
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

    public StationResponse create(StationUpsertRequest req) {
        requireServedArea(req.latitude(), req.longitude());
        Station s = new Station(req.name().trim(), req.address().trim(), req.city().trim(),
                req.latitude(), req.longitude(), req.totalCapacity(),
                req.openingHours(), req.contactPhone(), req.description());
        s.setStatus(parseStatus(req.status()));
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
                returnSlotsLeft);
    }

    private record StockCounts(long available, long docked) {
        private static final StockCounts EMPTY = new StockCounts(0, 0);
    }
}
