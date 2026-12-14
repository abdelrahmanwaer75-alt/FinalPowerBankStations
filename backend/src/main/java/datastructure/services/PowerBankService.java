package datastructure.services;

import datastructure.bst.PowerBankBST;
import datastructure.linkedlist.ActiveRentalList;
import datastructure.linkedlist.RentalHistoryList;
import datastructure.linkedlist.StatusHistoryList;
import datastructure.models.PowerBank;
import datastructure.models.RentalRecord;
import datastructure.models.Reservation;
import datastructure.models.Station;
import datastructure.models.StatusHistory;
import datastructure.models.WaitingRequest;
import datastructure.queue.GlobalWaitingQueue;
import datastructure.queue.ReservationQueue;
import datastructure.sorting.Sorting;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

/** Coordinates all inventory and rental transitions through the manual structures. */
public final class PowerBankService {
    private final PowerBankBST powerBanks = new PowerBankBST();
    private final ReservationQueue reservations = new ReservationQueue();
    private final GlobalWaitingQueue waitingRequests = new GlobalWaitingQueue();
    private final RentalHistoryList rentalHistory = new RentalHistoryList();
    private final ActiveRentalList activeRentals = new ActiveRentalList();
    private final StatusHistoryList statusHistory = new StatusHistoryList();
    private final DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private Station[] stations = new Station[10];
    private int stationCount;
    private int nextReservationId = 1;
    private int nextRentalId = 1;
    private int nextWaitingRequestId = 1;
    private long nextGeneratedPowerBankId = 1;

    public PowerBankService() { this(true); }

    public PowerBankService(boolean seedDemoData) {
        if (!seedDemoData) return;
        addStation(new Station(1, "Main Gate", 0, 0, true, 0.166667));
        addStation(new Station(2, "Library", 0, 0, true, 0.200000));
        addStation(new Station(3, "Food Court", 0, 0, true, 0.133333));
        addPowerBank(101, 1); addPowerBank(102, 1); addPowerBank(103, 1);
        addPowerBank(201, 2); addPowerBank(202, 2); addPowerBank(301, 3); addPowerBank(302, 3);
    }

    public PowerBankBST getPowerBanks() { return powerBanks; }
    public ReservationQueue getReservations() { return reservations; }
    public GlobalWaitingQueue getWaitingRequests() { return waitingRequests; }
    public RentalHistoryList getRentalHistory() { return rentalHistory; }
    public ActiveRentalList getActiveRentals() { return activeRentals; }
    public StatusHistoryList getStatusHistory() { return statusHistory; }

    public boolean addStation(Station station) {
        if (station == null || station.getId() <= 0 || station.getName() == null
                || station.getName().trim().isEmpty() || !Double.isFinite(station.getPricePerMinute())
                || station.getPricePerMinute() < 0 || station.getTotalPowerBanks() < 0
                || station.getAvailablePowerBanks() < 0
                || station.getAvailablePowerBanks() > station.getTotalPowerBanks()
                || findStation(station.getId()) != null) return false;
        ensureStationCapacity();
        stations[stationCount++] = station;
        return true;
    }

    /** Adds a station and creates its initial available inventory using generated device IDs. */
    public boolean addStationWithInitialPowerBanks(Station station, int initialAvailableCount) {
        if (station == null || initialAvailableCount < 0 || initialAvailableCount > 10_000 || station.getTotalPowerBanks() != 0
                || station.getAvailablePowerBanks() != 0 || (initialAvailableCount > 0 && !station.isActive())) return false;
        if (!addStation(station)) return false;
        return addPowerBanks(station.getId(), initialAvailableCount, "AVAILABLE") == initialAvailableCount;
    }

    public Station findStation(long id) {
        for (int i = 0; i < stationCount; i++) if (stations[i].getId() == id) return stations[i];
        return null;
    }

    public boolean updateStation(long id, String name, double price) {
        Station station = findStation(id);
        if (station == null || name == null || name.trim().isEmpty() || !Double.isFinite(price) || price < 0) return false;
        station.setName(name.trim());
        station.setPricePerMinute(price);
        return true;
    }

    public boolean deactivateStation(long id) {
        Station station = findStation(id);
        if (station == null) return false;
        station.setActive(false);
        return true;
    }

    public void displayStations() {
        if (stationCount == 0) { System.out.println("No stations found."); return; }
        for (int i = 0; i < stationCount; i++) System.out.println(stations[i]);
    }

    public Station[] getStationsSortedByAvailability() {
        Station[] result = new Station[stationCount];
        for (int i = 0; i < stationCount; i++) result[i] = stations[i];
        Sorting.sortStationsByAvailability(result);
        return result;
    }

    public boolean addPowerBank(long id, long stationId) {
        return addPowerBank(id, stationId, "AVAILABLE");
    }

    public boolean addPowerBank(long id, long stationId, String initialStatus) {
        Station station = findStation(stationId);
        String status = initialStatus == null ? "" : normalizeStatus(initialStatus);
        if (id <= 0 || station == null || !station.isActive() || powerBanks.search(id) != null
                || !(isAvailable(status) || "UNDER_MAINTENANCE".equals(status) || "UNAVAILABLE".equals(status))) return false;
        int availableDelta = isAvailable(status) ? 1 : 0;
        if (!canAdjustInventory(station, 1, availableDelta)) return false;
        PowerBank bank = new PowerBank(id, status, stationId);
        if (!powerBanks.insert(bank)) return false;
        adjustInventory(station, 1, availableDelta);
        statusHistory.insert(new StatusHistory(id, null, status, now()));
        if (id >= nextGeneratedPowerBankId && id < Long.MAX_VALUE) nextGeneratedPowerBankId = id + 1;
        if (isAvailable(status)) processNextWaiter(bank);
        return true;
    }

    /** Adds a requested quantity at an active station; returns how many units were added. */
    public int addPowerBanks(long stationId, int quantity, String initialStatus) {
        Station station = findStation(stationId);
        String status = initialStatus == null ? "" : normalizeStatus(initialStatus);
        if (station == null || !station.isActive() || quantity < 0 || quantity > 10_000
                || !(isAvailable(status) || "UNDER_MAINTENANCE".equals(status) || "UNAVAILABLE".equals(status))) return 0;
        if (quantity == 0) return 0;
        int availableDelta = isAvailable(status) ? quantity : 0;
        if (!canAdjustInventory(station, quantity, availableDelta)) return 0;
        int added = 0;
        while (added < quantity) {
            long id = nextGeneratedId();
            if (id <= 0 || !addPowerBank(id, stationId, status)) break;
            added++;
        }
        return added;
    }

    public PowerBank searchPowerBank(long id) { return powerBanks.search(id); }

    public boolean deletePowerBank(long id) {
        PowerBank bank = powerBanks.search(id);
        if (bank == null || isInUse(bank.getStatus())) return false;
        Station station = findStation(bank.getStationId());
        if (station != null && !canAdjustInventory(station, -1, isAvailable(bank.getStatus()) ? -1 : 0)) return false;
        if (!powerBanks.delete(id)) return false;
        if (station != null) adjustInventory(station, -1, isAvailable(bank.getStatus()) ? -1 : 0);
        // StatusHistoryList intentionally retains events after the inventory node is removed.
        return true;
    }

    public boolean updatePowerBankStatus(long id, String newStatus) {
        PowerBank bank = powerBanks.search(id);
        if (bank == null || newStatus == null || isInUse(bank.getStatus())) return false;
        String status = normalizeStatus(newStatus);
        if (!isOrdinaryStatus(status) || !canTransitionPowerBankStatus(bank.getStatus(), status)) return false;
        if (status.equals(bank.getStatus())) {
            if (isAvailable(status)) processNextWaiter(bank);
            return true;
        }
        if (isAvailable(status)) {
            Station station = findStation(bank.getStationId());
            if (station != null && !canAdjustInventory(station, 0, 1)) return false;
        }
        changeStatus(bank, status);
        if (isAvailable(status)) processNextWaiter(bank);
        return true;
    }

    /** Completes a return inspection; approval releases the unit and serves the oldest eligible waiter. */
    public boolean reviewReturnedPowerBank(long powerBankId, boolean approved) {
        PowerBank bank = powerBanks.search(powerBankId);
        if (bank == null || !"RETURNED_PENDING_REVIEW".equals(bank.getStatus())) return false;
        if (approved) {
            if (!canTransitionPowerBankStatus(bank.getStatus(), "AVAILABLE")) return false;
            Station station = findStation(bank.getStationId());
            if (station != null && !canAdjustInventory(station, 0, 1)) return false;
            changeStatus(bank, "AVAILABLE");
            processNextWaiter(bank);
        } else {
            if (!canTransitionPowerBankStatus(bank.getStatus(), "UNAVAILABLE")) return false;
            changeStatus(bank, "UNAVAILABLE");
        }
        return true;
    }

    /** Returns true for an immediate reservation; otherwise a request is queued if valid. */
    public boolean reservePowerBank(long customerId, long stationId) {
        Station station = findStation(stationId);
        if (customerId <= 0 || station == null || !station.isActive()) return false;
        PowerBank bank = findAvailableBank(stationId);
        if (bank == null) {
            createWaitingRequest(customerId, stationId);
            return false;
        }
        WaitingRequest oldest = waitingRequests.findNextEligible(bank);
        if (oldest != null) {
            processNextWaiter(bank);
            if (oldest.getCustomerId() == customerId) return true;
            createWaitingRequest(customerId, stationId);
            return false;
        }
        if (waitingRequests.searchByCustomerAndStation(customerId, stationId) != null) return false;
        return createReservation(customerId, station, bank);
    }

    /** Creates a single active wait request for the customer and station, returning its ID or 0. */
    public long createWaitingRequest(long customerId, long stationId) {
        Station station = findStation(stationId);
        if (customerId <= 0 || station == null || !station.isActive()
                || waitingRequests.searchByCustomerAndStation(customerId, stationId) != null) return 0;
        WaitingRequest request = new WaitingRequest(nextWaitingRequestId++, customerId, stationId, now(), "WAITING");
        if (!waitingRequests.enqueue(request)) return 0;
        PowerBank available = findAvailableBank(stationId);
        if (available != null) processNextWaiter(available);
        return request.getRequestId();
    }

    public boolean cancelWaitingRequest(long requestId) {
        return requestId > 0 && waitingRequests.cancelRequest(requestId);
    }

    public boolean startRental(long customerId, long powerBankId) {
        PowerBank bank = powerBanks.search(powerBankId);
        if (bank == null || customerId <= 0 || !"RESERVED".equals(bank.getStatus())) return false;
        Reservation reservation = reservations.findByPowerBank(customerId, powerBankId);
        if (reservation == null || activeRentals.searchByPowerBank(powerBankId) != null) return false;
        Station pickupStation = findStation(bank.getStationId());
        if (pickupStation == null) return false;
        RentalRecord rental = new RentalRecord(nextRentalId, customerId, powerBankId,
                bank.getStationId(), bank.getStationId(), now(), null, 0, pickupStation.getPricePerMinute());
        if (!activeRentals.insert(rental)) return false;
        if (!reservations.removeById(reservation.getId())) {
            activeRentals.delete(rental.getId());
            return false;
        }
        reservation.setStatus("ACTIVE");
        nextRentalId++;
        changeStatus(bank, "RENTED");
        return true;
    }

    /** Return closes billing immediately; the unit stays unavailable pending inspection, like the GUI workflow. */
    public boolean returnPowerBank(long customerId, long powerBankId, long returnStationId) {
        PowerBank bank = powerBanks.search(powerBankId);
        Station returnStation = findStation(returnStationId);
        RentalRecord active = activeRentals.searchByCustomerAndPowerBank(customerId, powerBankId);
        if (bank == null || returnStation == null || !returnStation.isActive()
                || !"RENTED".equals(bank.getStatus()) || active == null || active.isCompleted()
                || rentalHistory.search(active.getId()) != null) return false;
        Station startStation = findStation(active.getStartStationId());
        if (startStation == null) return false;

        LocalDateTime start;
        try { start = LocalDateTime.parse(active.getStartTime(), formatter); }
        catch (DateTimeParseException exception) { return false; }
        LocalDateTime end = LocalDateTime.now();
        long seconds = Math.max(0, Duration.between(start, end).getSeconds());
        long minutes = Math.max(1, (seconds + 59) / 60);
        double cost = minutes * active.getPricePerMinute();
        if (!Double.isFinite(cost) || cost < 0) return false;
        if (startStation != returnStation
                && (!canAdjustInventory(startStation, -1, 0) || !canAdjustInventory(returnStation, 1, 0))) return false;

        active.complete(returnStationId, end.format(formatter), cost);
        if (!activeRentals.delete(active.getId()) || !rentalHistory.insert(active)) return false;
        if (startStation != returnStation) {
            adjustInventory(startStation, -1, 0);
            adjustInventory(returnStation, 1, 0);
        }
        bank.setStationId(returnStationId);
        changeStatus(bank, "RETURNED_PENDING_REVIEW");
        return true;
    }

    public boolean cancelReservation(long reservationId) {
        if (reservationId <= 0) return false;
        for (Reservation reservation : reservations.toArray()) {
            if (reservation.getId() != reservationId || !"PENDING".equals(reservation.getStatus())) continue;
            PowerBank bank = powerBanks.search(reservation.getPowerBankId());
            if (bank != null && !"RESERVED".equals(bank.getStatus())) return false;
            Station station = bank == null ? null : findStation(bank.getStationId());
            if (station != null && !canAdjustInventory(station, 0, 1)) return false;
            reservation.setStatus("CANCELLED");
            if (!reservations.removeById(reservationId)) return false;
            if (bank != null) {
                changeStatus(bank, "AVAILABLE");
                // Queue processing must not depend on the station lookup succeeding.
                processNextWaiter(bank);
            }
            return true;
        }
        return false;
    }

    public boolean cancelNextReservation() {
        Reservation reservation = reservations.peek();
        return reservation != null && cancelReservation(reservation.getId());
    }

    public void displayInventory() { powerBanks.displayInOrder(); }
    public void displayWaitingQueue() { waitingRequests.display(); }
    public void displayActiveRentals() { activeRentals.display(); }
    public void displayRentalHistory() { rentalHistory.display(); }
    public void displayStatusHistory() { statusHistory.display(); }
    public void displayReservations() { reservations.display(); }

    public PowerBank[] getPowerBanksSortedById() {
        PowerBank[] result = new PowerBank[powerBanks.count()];
        powerBanks.copyToArray(result, new int[]{0});
        Sorting.sortPowerBanksById(result);
        return result;
    }

    public PowerBank[] getPowerBanksByStatus(String status) {
        if (status == null) return new PowerBank[0];
        PowerBank[] all = powerBanks.inOrderTraversal();
        int count = 0;
        for (PowerBank bank : all) if (status.equals(bank.getStatus())) count++;
        PowerBank[] matching = new PowerBank[count];
        int index = 0;
        for (PowerBank bank : all) if (status.equals(bank.getStatus())) matching[index++] = bank;
        return matching;
    }

    /** Shared allocation policy used by the database GUI and the in-memory service. */
    public static WaitingRequest assignNextWaitingRequest(GlobalWaitingQueue queue, PowerBank availableBank) {
        if (queue == null || availableBank == null) return null;
        return queue.takeNextEligible(availableBank);
    }

    /** Shared selection policy: the BST returns the lowest-ID available unit at a station. */
    public static PowerBank selectAvailablePowerBank(PowerBankBST inventory, long stationId) {
        return inventory == null ? null : inventory.findAvailable(stationId);
    }

    /** Shared state-machine rules for service and database GUI updates. */
    public static boolean canTransitionPowerBankStatus(String oldStatus, String newStatus) {
        if (oldStatus == null || newStatus == null) return false;
        String oldValue = normalizeStatus(oldStatus);
        String newValue = normalizeStatus(newStatus);
        if (oldValue.equals(newValue)) return isOrdinaryStatus(oldValue) || isInUse(oldValue);
        if ("AVAILABLE".equals(oldValue))
            return "RESERVED".equals(newValue) || "UNDER_MAINTENANCE".equals(newValue)
                    || "UNAVAILABLE".equals(newValue) || "RETIRED".equals(newValue);
        if ("RESERVED".equals(oldValue)) return "AVAILABLE".equals(newValue) || "RENTED".equals(newValue);
        if ("RENTED".equals(oldValue)) return "RETURNED_PENDING_REVIEW".equals(newValue);
        if ("RETURNED_PENDING_REVIEW".equals(oldValue))
            return "AVAILABLE".equals(newValue) || "UNAVAILABLE".equals(newValue);
        if ("UNDER_MAINTENANCE".equals(oldValue) || "UNAVAILABLE".equals(oldValue))
            return "AVAILABLE".equals(newValue) || "UNDER_MAINTENANCE".equals(newValue)
                    || "UNAVAILABLE".equals(newValue) || "RETIRED".equals(newValue);
        return false;
    }

    public Reservation[] getReservationsSortedByDate() {
        Reservation[] result = reservations.toArray();
        Sorting.sortReservationsByDate(result);
        return result;
    }

    public RentalRecord[] getRentalsSortedByDate() {
        RentalRecord[] result = rentalHistory.toArray();
        Sorting.sortRentalsByDate(result);
        return result;
    }

    public void displayReports() {
        int total = 0, available = 0, rented = 0, reserved = 0, maintenance = 0;
        for (PowerBank bank : getPowerBanksSortedById()) {
            total++;
            if ("AVAILABLE".equals(bank.getStatus())) available++;
            else if ("RENTED".equals(bank.getStatus())) rented++;
            else if ("RESERVED".equals(bank.getStatus())) reserved++;
            else if ("UNDER_MAINTENANCE".equals(bank.getStatus())) maintenance++;
        }
        System.out.println("Stations: " + stationCount);
        System.out.println("Total PowerBanks: " + total);
        System.out.println("Available: " + available);
        System.out.println("Rented: " + rented);
        System.out.println("Reserved: " + reserved);
        System.out.println("Maintenance: " + maintenance);
        System.out.println("Pending reservations: " + reservations.count());
        System.out.println("Active waiting requests: " + waitingRequests.count());
        System.out.println("Completed rentals: " + rentalHistory.count());
    }

    private boolean createReservation(long customerId, Station station, PowerBank bank) {
        if (!"AVAILABLE".equals(bank.getStatus()) || !canAdjustInventory(station, 0, -1)) return false;
        Reservation reservation = new Reservation(nextReservationId, customerId, station.getId(), bank.getId(), now(), "PENDING");
        if (!reservations.enqueue(reservation)) return false;
        changeStatus(bank, "RESERVED");
        nextReservationId++;
        return true;
    }

    private void processNextWaiter(PowerBank bank) {
        if (bank == null || !"AVAILABLE".equals(bank.getStatus())) return;
        Station station = findStation(bank.getStationId());
        if (station != null && station.getAvailablePowerBanks() <= 0) return;
        WaitingRequest request = assignNextWaitingRequest(waitingRequests, bank);
        if (request == null) return;
        changeStatus(bank, "RESERVED");
        Reservation reservation = new Reservation(nextReservationId, request.getCustomerId(),
                request.getPreferredStationId(), bank.getId(), now(), "PENDING");
        if (reservations.enqueue(reservation)) nextReservationId++;
        else {
            changeStatus(bank, "AVAILABLE");
            request.requeue();
            waitingRequests.enqueue(request);
        }
    }

    private void changeStatus(PowerBank bank, String newStatus) {
        String oldStatus = bank.getStatus();
        if (newStatus.equals(oldStatus)) return;
        if (!canTransitionPowerBankStatus(oldStatus, newStatus))
            throw new IllegalStateException("Invalid PowerBank status transition: " + oldStatus + " -> " + newStatus + ".");
        Station station = findStation(bank.getStationId());
        int availableDelta = (isAvailable(newStatus) ? 1 : 0) - (isAvailable(oldStatus) ? 1 : 0);
        if (station != null && availableDelta != 0 && !canAdjustInventory(station, 0, availableDelta))
            throw new IllegalStateException("Station inventory would become inconsistent for station " + station.getId() + ".");
        bank.setStatus(newStatus);
        if (station != null && availableDelta != 0) adjustInventory(station, 0, availableDelta);
        statusHistory.insert(new StatusHistory(bank.getId(), oldStatus, newStatus, now()));
    }

    private static boolean canAdjustInventory(Station station, int totalDelta, int availableDelta) {
        int total = station.getTotalPowerBanks() + totalDelta;
        int available = station.getAvailablePowerBanks() + availableDelta;
        return total >= 0 && available >= 0 && available <= total;
    }

    private static void adjustInventory(Station station, int totalDelta, int availableDelta) {
        if (!canAdjustInventory(station, totalDelta, availableDelta))
            throw new IllegalStateException("Station inventory cannot become negative or exceed total inventory.");
        station.setTotalPowerBanks(station.getTotalPowerBanks() + totalDelta);
        station.setAvailablePowerBanks(station.getAvailablePowerBanks() + availableDelta);
    }

    private static boolean isAvailable(String status) { return "AVAILABLE".equals(status); }
    private static boolean isInUse(String status) {
        return "RENTED".equals(status) || "RESERVED".equals(status) || "RETURNED_PENDING_REVIEW".equals(status);
    }
    private static boolean isOrdinaryStatus(String status) {
        return isAvailable(status) || "UNDER_MAINTENANCE".equals(status)
                || "UNAVAILABLE".equals(status) || "RETIRED".equals(status);
    }
    private static String normalizeStatus(String value) {
        String status = value.trim().toUpperCase(java.util.Locale.ROOT);
        return "MAINTENANCE".equals(status) ? "UNDER_MAINTENANCE" : status;
    }
    private static String now() { return LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")); }

    private PowerBank findAvailableBank(long stationId) { return selectAvailablePowerBank(powerBanks, stationId); }

    private long nextGeneratedId() {
        long candidate = nextGeneratedPowerBankId;
        if (candidate <= 0) return -1;
        while (powerBanks.search(candidate) != null) {
            if (candidate == Long.MAX_VALUE) return -1;
            candidate++;
        }
        nextGeneratedPowerBankId = candidate == Long.MAX_VALUE ? -1 : candidate + 1;
        return candidate;
    }

    private void ensureStationCapacity() {
        if (stationCount < stations.length) return;
        Station[] bigger = new Station[stations.length * 2];
        for (int i = 0; i < stations.length; i++) bigger[i] = stations[i];
        stations = bigger;
    }
}
