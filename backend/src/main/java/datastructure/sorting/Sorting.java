package datastructure.sorting;

import datastructure.models.PowerBank;
import datastructure.models.Station;
import datastructure.models.Reservation;
import datastructure.models.RentalRecord;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

/** Manual insertion sorts used by both the console and GUI reports. */
public final class Sorting {
    private static final DateTimeFormatter[] DATE_FORMATS = {
            DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss"),
            DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm"),
            DateTimeFormatter.ISO_LOCAL_DATE_TIME
    };

    private Sorting() { }

    public static void sortPowerBanksById(PowerBank[] array) {
        if (array == null) return;
        for (int i = 1; i < array.length; i++) {
            PowerBank key = array[i];
            int j = i - 1;
            while (j >= 0 && comparePowerBanks(array[j], key) > 0) {
                array[j + 1] = array[j];
                j--;
            }
            array[j + 1] = key;
        }
    }

    public static void sortStationsByAvailability(Station[] array) {
        if (array == null) return;
        for (int i = 1; i < array.length; i++) {
            Station key = array[i];
            int j = i - 1;
            while (j >= 0 && compareStations(array[j], key) > 0) {
                array[j + 1] = array[j];
                j--;
            }
            array[j + 1] = key;
        }
    }

    /** Oldest valid reservation date first; invalid or missing dates remain at the end. */
    public static void sortReservationsByDate(Reservation[] array) {
        if (array == null) return;
        for (int i = 1; i < array.length; i++) {
            Reservation key = array[i];
            int j = i - 1;
            while (j >= 0 && compareReservations(array[j], key) > 0) {
                array[j + 1] = array[j];
                j--;
            }
            array[j + 1] = key;
        }
    }

    /** Sorts completed rental records by start date, oldest first. */
    public static void sortRentalsByDate(RentalRecord[] array) {
        if (array == null) return;
        for (int i = 1; i < array.length; i++) {
            RentalRecord key = array[i];
            int j = i - 1;
            while (j >= 0 && compareRentals(array[j], key) > 0) {
                array[j + 1] = array[j];
                j--;
            }
            array[j + 1] = key;
        }
    }

    public static void sortRentalsByStartDate(RentalRecord[] array) { sortRentalsByDate(array); }

    private static int comparePowerBanks(PowerBank left, PowerBank right) {
        if (left == null) return right == null ? 0 : 1;
        if (right == null) return -1;
        return Long.compare(left.getId(), right.getId());
    }

    private static int compareStations(Station left, Station right) {
        if (left == null) return right == null ? 0 : 1;
        if (right == null) return -1;
        return Integer.compare(right.getAvailablePowerBanks(), left.getAvailablePowerBanks());
    }

    private static int compareReservations(Reservation left, Reservation right) {
        if (left == null) return right == null ? 0 : 1;
        if (right == null) return -1;
        return compareDates(left.getReservationDate(), right.getReservationDate());
    }

    private static int compareRentals(RentalRecord left, RentalRecord right) {
        if (left == null) return right == null ? 0 : 1;
        if (right == null) return -1;
        return compareDates(left.getStartTime(), right.getStartTime());
    }

    private static int compareDates(String left, String right) {
        LocalDateTime leftDate = parseDate(left);
        LocalDateTime rightDate = parseDate(right);
        if (leftDate != null && rightDate != null) return leftDate.compareTo(rightDate);
        if (leftDate != null) return -1;
        if (rightDate != null) return 1;
        return 0;
    }

    private static LocalDateTime parseDate(String value) {
        if (value == null || value.isBlank()) return null;
        try { return LocalDateTime.parse(value, DateTimeFormatter.ISO_LOCAL_DATE_TIME); }
        catch (DateTimeParseException ignored) { }
        for (DateTimeFormatter format : DATE_FORMATS) {
            try { return LocalDateTime.parse(value, format); }
            catch (DateTimeParseException ignored) { }
        }
        try { return LocalDate.parse(value, DateTimeFormatter.ISO_LOCAL_DATE).atStartOfDay(); }
        catch (DateTimeParseException ignored) { return null; }
    }
}
