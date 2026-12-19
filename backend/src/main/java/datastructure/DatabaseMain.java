package datastructure;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.format.DateTimeFormatter;
import java.util.Scanner;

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
import datastructure.utils.InputHelper;

public final class DatabaseMain {
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final String DEFAULT_DATABASE = "powerbank_data_structures";

    // Creates a new DatabaseMain.
    private DatabaseMain() { }

    // Starts the application.
    public static void main(String[] args) {
        String url = env("DS_DB_URL", "jdbc:mysql://" + env("DS_DB_HOST","localhost") + ":"
                + env("DS_DB_PORT","3306") + "/" + env("DS_DB_NAME",DEFAULT_DATABASE)
                + "?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Africa/Cairo");
        String user = env("DS_DB_USER", "root");
        String password = env("DS_DB_PASSWORD", "");
        Scanner scanner = new Scanner(System.in);
        InputHelper input = new InputHelper(scanner);
        Snapshot snapshot;

        try {
            snapshot = loadSnapshot(url, user, password);
            System.out.println("Connected to the separate Data Structures database. Loaded its current data.");
        } catch (SQLException exception) {
            System.err.println("Could not load the Data Structures database: " + friendlyDatabaseError(exception));
            scanner.close();
            return;
        }

        int choice;
        do {
            System.out.println("\n========== POWERBANK DATA STRUCTURES / MYSQL ==========");
            System.out.println("1. PowerBank inventory (BST, ID order)");
            System.out.println("2. Stations sorted by availability");
            System.out.println("3. Active reservations");
            System.out.println("4. Global waiting queue");
            System.out.println("5. Active rentals");
            System.out.println("6. Completed rental history");
            System.out.println("7. PowerBank status history");
            System.out.println("8. Reload data from MySQL");
            System.out.println("9. Reservations sorted by request date");
            System.out.println("10. Completed rentals sorted by start date");
            System.out.println("11. Data structure counts");
            System.out.println("0. Exit");
            choice = input.readInt("Choose: ");
            switch (choice) {
                case 1 -> snapshot.powerBanks.displayInOrder();
                case 2 -> {
                    Station[] stations = snapshot.stations.clone();
                    Sorting.sortStationsByAvailability(stations);
                    print(stations);
                }
                case 3 -> snapshot.reservations.display();
                case 4 -> snapshot.waitingQueue.display();
                case 5 -> snapshot.activeRentals.display();
                case 6 -> snapshot.rentalHistory.display();
                case 7 -> snapshot.statusHistory.display();
                case 8 -> {
                    try {
                        snapshot = loadSnapshot(url, user, password);
                        System.out.println("Database snapshot refreshed.");
                    } catch (SQLException exception) {
                        System.err.println("Reload failed: " + friendlyDatabaseError(exception));
                    }
                }
                case 9 -> {
                    Reservation[] reservations = snapshot.reservations.toArray();
                    Sorting.sortReservationsByDate(reservations);
                    print(reservations);
                }
                case 10 -> {
                    RentalRecord[] rentals = snapshot.rentalHistory.toArray();
                    Sorting.sortRentalsByStartDate(rentals);
                    print(rentals);
                }
                case 11 -> snapshot.printCounts();
                case 0 -> System.out.println("Goodbye.");
                default -> System.out.println("Invalid choice.");
            }
        } while (choice != 0);
        scanner.close();
    }

    // Loads the snapshot.
    private static Snapshot loadSnapshot(String url, String user, String password) throws SQLException {
        Snapshot data = new Snapshot();
        try (Connection connection = DriverManager.getConnection(url, user, password)) {
            loadStations(connection, data);
            loadPowerBanks(connection, data);
            loadReservations(connection, data);
            loadWaitingQueue(connection, data);
            loadRentals(connection, data);
            loadStatusHistory(connection, data);
        }
        return data;
    }

    // Loads the stations.
    private static void loadStations(Connection connection, Snapshot data) throws SQLException {
        String sql = "SELECT s.id, s.name, s.status, s.total_capacity, "
                + "COUNT(p.id) AS bank_count, "
                + "SUM(CASE WHEN p.status='AVAILABLE' THEN 1 ELSE 0 END) AS available_count, "
                + "COALESCE((SELECT ds.price_per_minute FROM ds_settings ds WHERE ds.id=1), 0) AS price_per_minute "
                + "FROM stations s LEFT JOIN powerbanks p ON p.station_id=s.id "
                + "GROUP BY s.id, s.name, s.status, s.total_capacity ORDER BY s.id";
        try (PreparedStatement statement = connection.prepareStatement(sql); ResultSet rows = statement.executeQuery()) {
            while (rows.next()) {
                int total = rows.getInt("bank_count");
                int available = rows.getInt("available_count");
                data.addStation(new Station(rows.getLong("id"), rows.getString("name"), total, available,
                        "ACTIVE".equals(rows.getString("status")), rows.getDouble("price_per_minute")));
            }
        }
    }

    // Loads the power banks.
    private static void loadPowerBanks(Connection connection, Snapshot data) throws SQLException {
        String sql = "SELECT id, station_id, status FROM powerbanks ORDER BY id";
        try (PreparedStatement statement = connection.prepareStatement(sql); ResultSet rows = statement.executeQuery()) {
            while (rows.next()) {
                long stationId = rows.getLong("station_id");
                if (rows.wasNull()) stationId = 0;
                data.powerBanks.insert(new PowerBank(rows.getLong("id"), rows.getString("status"), stationId));
            }
        }
    }

    // Loads the reservations.
    private static void loadReservations(Connection connection, Snapshot data) throws SQLException {
        String sql = "SELECT id, user_id, station_id, powerbank_id, created_at, status FROM reservations "
                + "WHERE status IN ('PENDING','CONFIRMED') ORDER BY created_at, id";
        try (PreparedStatement statement = connection.prepareStatement(sql); ResultSet rows = statement.executeQuery()) {
            while (rows.next()) {
                long bankId = rows.getLong("powerbank_id");
                if (rows.wasNull()) bankId = 0;
                data.reservations.enqueue(new Reservation(rows.getLong("id"), rows.getLong("user_id"),
                        rows.getLong("station_id"), bankId, date(rows, "created_at"), rows.getString("status")));
            }
        }
    }

    // Loads the waiting queue.
    private static void loadWaitingQueue(Connection connection, Snapshot data) throws SQLException {
        String sql = "SELECT id, user_id, station_id, created_at, status FROM waiting_list "
                + "WHERE status='WAITING' ORDER BY created_at, id";
        try (PreparedStatement statement = connection.prepareStatement(sql); ResultSet rows = statement.executeQuery()) {
            while (rows.next()) {
                data.waitingQueue.enqueue(new WaitingRequest(rows.getLong("id"), rows.getLong("user_id"),
                        rows.getLong("station_id"), date(rows, "created_at"), rows.getString("status")));
            }
        }
    }

    // Loads the rentals.
    private static void loadRentals(Connection connection, Snapshot data) throws SQLException {
        String activeSql = "SELECT id,user_id,powerbank_id,pickup_station_id,start_time,end_time,"
                + "COALESCE(final_cost,0) AS cost "
                + "FROM rentals WHERE status='ACTIVE' ORDER BY start_time,id";
        try (PreparedStatement statement = connection.prepareStatement(activeSql); ResultSet rows = statement.executeQuery()) {
            while (rows.next()) {
                data.activeRentals.insert(rental(rows, 0));
            }
        }

        String historySql = "SELECT r.id,r.user_id,r.powerbank_id,r.pickup_station_id,ret.return_station_id,"
                + "r.start_time,r.end_time,COALESCE(ret.final_cost,r.final_cost,0) AS cost "
                + "FROM rentals r LEFT JOIN ds_returns ret ON ret.rental_id=r.id "
                + "WHERE r.status='COMPLETED' ORDER BY r.end_time,r.id";
        try (PreparedStatement statement = connection.prepareStatement(historySql); ResultSet rows = statement.executeQuery()) {
            while (rows.next()) {
                long returnStation = rows.getLong("return_station_id");
                if (rows.wasNull()) returnStation = 0;
                data.rentalHistory.insert(rental(rows, returnStation));
            }
        }
    }

    // Returns the rental.
    private static RentalRecord rental(ResultSet rows, long returnStationId) throws SQLException {
        long startStation = rows.getLong("pickup_station_id");
        String endTime = date(rows, "end_time");
        return new RentalRecord(rows.getLong("id"), rows.getLong("user_id"), rows.getLong("powerbank_id"),
                startStation, returnStationId, date(rows, "start_time"), endTime, rows.getDouble("cost"));
    }

    // Loads the status history.
    private static void loadStatusHistory(Connection connection, Snapshot data) throws SQLException {
        String sql = "SELECT id,powerbank_id,old_status,new_status,changed_at FROM powerbank_status_history ORDER BY changed_at,id";
        try (PreparedStatement statement = connection.prepareStatement(sql); ResultSet rows = statement.executeQuery()) {
            while (rows.next()) data.statusHistory.insert(new StatusHistory(rows.getLong("id"),rows.getLong("powerbank_id"),
                    rows.getString("old_status"), rows.getString("new_status"), date(rows, "changed_at")));
        }
    }

    // Returns the date.
    private static String date(ResultSet rows, String column) throws SQLException {
        java.sql.Timestamp value = rows.getTimestamp(column);
        return value == null ? null : value.toLocalDateTime().format(DATE_FORMAT);
    }

    // Returns the env.
    private static String env(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value;
    }

    // Returns the friendly database error.
    private static String friendlyDatabaseError(SQLException error) {
        String message=error.getMessage()==null?"":error.getMessage().toLowerCase(java.util.Locale.ROOT);
        if(message.contains("unknown database"))return "The separate database '"+DEFAULT_DATABASE+"' has not been created. Run src/main/java/datastructure/database/schema.sql in MySQL.";
        if(message.contains("access denied"))return "MySQL rejected DS_DB_USER or DS_DB_PASSWORD. Check the saved Data Structures database credentials.";
        if(message.contains("communications link failure")||message.contains("connection refused"))return "MySQL is not reachable. Start the MySQL service and check DS_DB_HOST and DS_DB_PORT.";
        if(error.getErrorCode()==1146||message.contains("doesn't exist"))return "A required Data Structures table is missing. Apply src/main/java/datastructure/database/schema.sql.";
        return "Check that MySQL is running, DS_DB settings are correct, and the Data Structures schema is installed.";
    }

    // Prints a station.
    private static void print(Station[] stations) {
        if (stations.length == 0) System.out.println("No stations found.");
        for (Station station : stations) System.out.println(station);
    }

    // Prints a reservation.
    private static void print(Reservation[] reservations) {
        if (reservations.length == 0) System.out.println("No active reservations.");
        for (Reservation reservation : reservations) System.out.println(reservation);
    }

    // Prints a rental record.
    private static void print(RentalRecord[] rentals) {
        if (rentals.length == 0) System.out.println("No completed rentals.");
        for (RentalRecord rental : rentals) System.out.println(rental);
    }

    private static final class Snapshot {
        private final PowerBankBST powerBanks = new PowerBankBST();
        private final ReservationQueue reservations = new ReservationQueue();
        private final GlobalWaitingQueue waitingQueue = new GlobalWaitingQueue();
        private final ActiveRentalList activeRentals = new ActiveRentalList();
        private final RentalHistoryList rentalHistory = new RentalHistoryList();
        private final StatusHistoryList statusHistory = new StatusHistoryList();
        private Station[] stations = new Station[0];

        // Adds the station.
        private void addStation(Station station) {
            Station[] expanded = new Station[stations.length + 1];
            System.arraycopy(stations, 0, expanded, 0, stations.length);
            expanded[stations.length] = station;
            stations = expanded;
        }

        // Prints the counts.
        private void printCounts() {
            System.out.println("Stations: " + stations.length);
            System.out.println("PowerBanks: " + powerBanks.count());
            System.out.println("Active reservations: " + reservations.count());
            System.out.println("Waiting requests: " + waitingQueue.count());
            System.out.println("Active rentals: " + activeRentals.count());
            System.out.println("Completed rentals: " + rentalHistory.count());
            System.out.println("Status events: " + statusHistory.count());
        }
    }
}
