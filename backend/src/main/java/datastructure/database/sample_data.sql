-- Optional demo records for the separate Data Structures database only.
USE powerbank_data_structures;

START TRANSACTION;

INSERT IGNORE INTO stations (id, name, total_capacity, status) VALUES
    (1, 'Main Gate', 8, 'ACTIVE'),
    (2, 'Library', 6, 'ACTIVE'),
    (3, 'Food Court', 5, 'ACTIVE');

INSERT IGNORE INTO powerbanks (id, station_id, status) VALUES
    (101, 1, 'AVAILABLE'),
    (102, 1, 'RESERVED'),
    (103, 2, 'RENTED'),
    (104, 2, 'AVAILABLE'),
    (105, 3, 'AVAILABLE');

INSERT IGNORE INTO reservations (id, user_id, station_id, powerbank_id, status, created_at) VALUES
    (1, 1001, 1, 102, 'PENDING', CURRENT_TIMESTAMP - INTERVAL 10 MINUTE);

INSERT IGNORE INTO waiting_list (id, user_id, station_id, status, created_at) VALUES
    (1, 2001, 1, 'WAITING', CURRENT_TIMESTAMP - INTERVAL 9 MINUTE),
    (2, 2002, 2, 'WAITING', CURRENT_TIMESTAMP - INTERVAL 7 MINUTE),
    (3, 2003, 1, 'WAITING', CURRENT_TIMESTAMP - INTERVAL 5 MINUTE);

INSERT IGNORE INTO rentals (id, user_id, powerbank_id, pickup_station_id, status, start_time) VALUES
    (1, 1003, 103, 2, 'ACTIVE', CURRENT_TIMESTAMP - INTERVAL 35 MINUTE);

INSERT IGNORE INTO rentals (id, user_id, powerbank_id, pickup_station_id, status,
                            start_time, end_time, final_cost) VALUES
    (2, 1004, 104, 2, 'COMPLETED', CURRENT_TIMESTAMP - INTERVAL 2 HOUR,
     CURRENT_TIMESTAMP - INTERVAL 1 HOUR, 12.50);

COMMIT;
