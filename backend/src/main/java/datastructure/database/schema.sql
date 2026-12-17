-- Independent database for the Data Structures workbench.
-- This script does not copy, modify, or delete anything in powerbank_stations.
CREATE DATABASE IF NOT EXISTS powerbank_data_structures
    CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE powerbank_data_structures;

CREATE TABLE IF NOT EXISTS stations (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(120) NOT NULL,
    total_capacity INT UNSIGNED NOT NULL DEFAULT 0,
    status ENUM('ACTIVE','INACTIVE') NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB;

-- GUI-created records receive a generated customer ID. Existing user_id values
-- are imported below so older reservations and rentals remain understandable.
CREATE TABLE IF NOT EXISTS customers (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
    display_name VARCHAR(120) NOT NULL DEFAULT 'GUI Customer',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS ds_settings (
    id TINYINT UNSIGNED NOT NULL PRIMARY KEY,
    base_fee DECIMAL(10,2) NOT NULL DEFAULT 0.00,
    price_per_minute DECIMAL(10,6) NOT NULL DEFAULT 0.133333,
    free_minutes INT UNSIGNED NOT NULL DEFAULT 5,
    daily_max_fee DECIMAL(10,2) NULL DEFAULT 40.00
) ENGINE=InnoDB;
INSERT IGNORE INTO ds_settings (id) VALUES (1);

CREATE TABLE IF NOT EXISTS powerbanks (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
    station_id BIGINT UNSIGNED NULL,
    status ENUM('AVAILABLE','RESERVED','RENTED','RETURNED_PENDING_REVIEW',
                'UNDER_MAINTENANCE','UNAVAILABLE','RETIRED') NOT NULL DEFAULT 'AVAILABLE',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_ds_powerbank_station FOREIGN KEY (station_id)
        REFERENCES stations(id) ON DELETE SET NULL,
    INDEX idx_ds_powerbank_station_status (station_id, status)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS reservations (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT UNSIGNED NOT NULL,
    station_id BIGINT UNSIGNED NOT NULL,
    powerbank_id BIGINT UNSIGNED NULL,
    expires_at TIMESTAMP NULL,
    status ENUM('PENDING','CONFIRMED','ACTIVE','CANCELLED','EXPIRED') NOT NULL DEFAULT 'PENDING',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_ds_reservation_station FOREIGN KEY (station_id)
        REFERENCES stations(id) ON DELETE RESTRICT,
    CONSTRAINT fk_ds_reservation_powerbank FOREIGN KEY (powerbank_id)
        REFERENCES powerbanks(id) ON DELETE SET NULL,
    INDEX idx_ds_reservation_status_date (status, created_at)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS waiting_list (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT UNSIGNED NOT NULL,
    station_id BIGINT UNSIGNED NOT NULL,
    status ENUM('WAITING','NOTIFIED','CANCELLED','FULFILLED') NOT NULL DEFAULT 'WAITING',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_ds_waiting_station FOREIGN KEY (station_id)
        REFERENCES stations(id) ON DELETE RESTRICT,
    INDEX idx_ds_waiting_fifo (status, created_at, id),
    INDEX idx_ds_waiting_station (station_id, status)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS rentals (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
    reservation_id BIGINT UNSIGNED NULL UNIQUE,
    user_id BIGINT UNSIGNED NOT NULL,
    powerbank_id BIGINT UNSIGNED NOT NULL,
    pickup_station_id BIGINT UNSIGNED NOT NULL,
    status ENUM('ACTIVE','COMPLETED','CANCELLED') NOT NULL DEFAULT 'ACTIVE',
    start_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    end_time TIMESTAMP NULL,
    duration_minutes INT UNSIGNED NULL,
    final_cost DECIMAL(10,2) NULL,
    pricing_base_fee DECIMAL(10,2) NOT NULL DEFAULT 0.00,
    price_per_minute DECIMAL(10,6) NOT NULL DEFAULT 0.133333,
    free_minutes INT UNSIGNED NOT NULL DEFAULT 5,
    daily_max_fee DECIMAL(10,2) NULL DEFAULT 40.00,
    CONSTRAINT fk_ds_rental_powerbank FOREIGN KEY (powerbank_id)
        REFERENCES powerbanks(id) ON DELETE RESTRICT,
    CONSTRAINT fk_ds_rental_station FOREIGN KEY (pickup_station_id)
        REFERENCES stations(id) ON DELETE RESTRICT,
    CONSTRAINT fk_ds_rental_reservation FOREIGN KEY (reservation_id)
        REFERENCES reservations(id) ON DELETE RESTRICT,
    INDEX idx_ds_rental_status_start (status, start_time)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS ds_returns (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
    rental_id BIGINT UNSIGNED NOT NULL UNIQUE,
    powerbank_id BIGINT UNSIGNED NOT NULL,
    return_station_id BIGINT UNSIGNED NOT NULL,
    returned_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    duration_minutes INT UNSIGNED NOT NULL,
    final_cost DECIMAL(10,2) NOT NULL,
    status ENUM('PENDING_REVIEW','APPROVED','REQUIRES_MANUAL_REVIEW','REJECTED') NOT NULL DEFAULT 'PENDING_REVIEW',
    notes VARCHAR(500) NULL,
    CONSTRAINT fk_ds_return_rental FOREIGN KEY (rental_id)
        REFERENCES rentals(id) ON DELETE RESTRICT,
    CONSTRAINT fk_ds_return_bank FOREIGN KEY (powerbank_id)
        REFERENCES powerbanks(id) ON DELETE RESTRICT,
    CONSTRAINT fk_ds_return_station FOREIGN KEY (return_station_id)
        REFERENCES stations(id) ON DELETE RESTRICT
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS powerbank_status_history (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
    powerbank_id BIGINT UNSIGNED NOT NULL,
    old_status VARCHAR(40) NULL,
    new_status VARCHAR(40) NOT NULL,
    changed_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_ds_status_bank FOREIGN KEY (powerbank_id)
        REFERENCES powerbanks(id) ON DELETE RESTRICT,
    INDEX idx_ds_status_bank_time (powerbank_id, changed_at, id)
) ENGINE=InnoDB;

INSERT IGNORE INTO customers (id,display_name)
SELECT ids.user_id,'Existing customer'
FROM (
    SELECT user_id FROM reservations
    UNION SELECT user_id FROM waiting_list
    UNION SELECT user_id FROM rentals
) AS ids;

UPDATE reservations SET expires_at=DATE_ADD(created_at, INTERVAL 15 MINUTE) WHERE expires_at IS NULL;

DROP TRIGGER IF EXISTS trg_ds_powerbanks_status_insert;
DROP TRIGGER IF EXISTS trg_ds_powerbanks_status_update;

DELIMITER $$
CREATE TRIGGER trg_ds_powerbanks_status_insert
AFTER INSERT ON powerbanks
FOR EACH ROW
BEGIN
    INSERT INTO powerbank_status_history (powerbank_id, old_status, new_status)
    VALUES (NEW.id, NULL, NEW.status);
END$$

CREATE TRIGGER trg_ds_powerbanks_status_update
AFTER UPDATE ON powerbanks
FOR EACH ROW
BEGIN
    IF NOT (OLD.status <=> NEW.status) THEN
        INSERT INTO powerbank_status_history (powerbank_id, old_status, new_status)
        VALUES (NEW.id, OLD.status, NEW.status);
    END IF;
END$$
DELIMITER ;
