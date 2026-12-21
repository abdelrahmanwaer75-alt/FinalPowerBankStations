package datastructure.sorting;

import datastructure.models.PowerBank;
import datastructure.models.Station;
import datastructure.models.Reservation;
import datastructure.models.RentalRecord;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

public final class Sorting {
    private static final DateTimeFormatter[] DATE_FORMATS = {
            DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss"),
            DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm"),
            DateTimeFormatter.ISO_LOCAL_DATE_TIME
    };

    // Creates a new Sorting.
    private Sorting() { }

    // Quick sort: ids are unique, so stability is not needed and the average case is fastest.
    public static void sortPowerBanksById(PowerBank[] array) {
        if (array == null || array.length < 2) return;
        quickSortPowerBanks(array, 0, array.length - 1);
    }

    // Updates the quick sort power banks.
    private static void quickSortPowerBanks(PowerBank[] array, int low, int high) {
        while (low < high) {
            int pivot = partitionPowerBanks(array, low, high);

            if (pivot - low < high - pivot) {
                quickSortPowerBanks(array, low, pivot - 1);
                low = pivot + 1;
            } else {
                quickSortPowerBanks(array, pivot + 1, high);
                high = pivot - 1;
            }
        }
    }

    // Returns the partition power banks.
    private static int partitionPowerBanks(PowerBank[] array, int low, int high) {
        int middle = low + (high - low) / 2;
        swapPowerBanks(array, middle, high);
        PowerBank pivot = array[high];
        int boundary = low;
        for (int i = low; i < high; i++) {
            if (comparePowerBanks(array[i], pivot) <= 0) {
                swapPowerBanks(array, i, boundary);
                boundary++;
            }
        }
        swapPowerBanks(array, boundary, high);
        return boundary;
    }

    // Swaps two positions in the array.
    private static void swapPowerBanks(PowerBank[] array, int first, int second) {
        PowerBank value = array[first];
        array[first] = array[second];
        array[second] = value;
    }

    // Sorts the stations by availability.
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

    // Oldest valid reservation date first; invalid or missing dates remain at the end.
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

    // Sorts the rentals by date.
    public static void sortRentalsByDate(RentalRecord[] array) {
        if (array == null || array.length < 2) return;
        mergeSortRentals(array, new RentalRecord[array.length], 0, array.length - 1);
    }

    // Merges the sort rentals.
    private static void mergeSortRentals(RentalRecord[] array, RentalRecord[] buffer, int low, int high) {
        if (low >= high) return;
        int middle = low + (high - low) / 2;
        mergeSortRentals(array, buffer, low, middle);
        mergeSortRentals(array, buffer, middle + 1, high);
        mergeRentals(array, buffer, low, middle, high);
    }

    // Merges the rentals.
    private static void mergeRentals(RentalRecord[] array, RentalRecord[] buffer, int low, int middle, int high) {
        for (int i = low; i <= high; i++) buffer[i] = array[i];
        int left = low;
        int right = middle + 1;
        for (int target = low; target <= high; target++) {
            if (left > middle) array[target] = buffer[right++];
            else if (right > high) array[target] = buffer[left++];
            else if (compareRentals(buffer[left], buffer[right]) <= 0) array[target] = buffer[left++];
            else array[target] = buffer[right++];
        }
    }

    // Sorts the rentals by start date.
    public static void sortRentalsByStartDate(RentalRecord[] array) { sortRentalsByDate(array); }

    // Returns the compare power banks.
    private static int comparePowerBanks(PowerBank left, PowerBank right) {
        if (left == null) return right == null ? 0 : 1;
        if (right == null) return -1;
        return Long.compare(left.getId(), right.getId());
    }

    // Returns the compare stations.
    private static int compareStations(Station left, Station right) {
        if (left == null) return right == null ? 0 : 1;
        if (right == null) return -1;
        return Integer.compare(right.getAvailablePowerBanks(), left.getAvailablePowerBanks());
    }

    // Returns the compare reservations.
    private static int compareReservations(Reservation left, Reservation right) {
        if (left == null) return right == null ? 0 : 1;
        if (right == null) return -1;
        int byDate = compareDates(left.getReservationDate(), right.getReservationDate());
        if (byDate != 0) return byDate;
        return Long.compare(left.getId(), right.getId());
    }

    // Returns the compare rentals. Equal or unreadable dates fall back to the id, which
    // grows with every rental, so the order never depends on how the database returned rows.
    private static int compareRentals(RentalRecord left, RentalRecord right) {
        if (left == null) return right == null ? 0 : 1;
        if (right == null) return -1;
        int byDate = compareDates(left.getStartTime(), right.getStartTime());
        if (byDate != 0) return byDate;
        return Long.compare(left.getId(), right.getId());
    }

    // Returns the compare dates.
    private static int compareDates(String left, String right) {
        LocalDateTime leftDate = parseDate(left);
        LocalDateTime rightDate = parseDate(right);
        if (leftDate != null && rightDate != null) return leftDate.compareTo(rightDate);
        if (leftDate != null) return -1;
        if (rightDate != null) return 1;
        return 0;
    }

    // Parses the date.
    private static LocalDateTime parseDate(String value) { return parseTimestamp(value); }

    /**
     * One timestamp reader for every structure. The service builds its records from
     * Instant.toString(), which ends in Z, so a reader that only knows local date-times
     * returns null for every row and the ordering silently falls back to the database.
     */
    public static LocalDateTime parseTimestamp(String value) {
        if (value == null || value.isBlank()) return null;
        String text = value.trim();
        // The service builds its records from Instant.toString(), which ends in Z, and
        // from offsets like +02:00. Neither is a LocalDateTime, so both used to fall
        // through to null and every row compared equal.
        try { return LocalDateTime.ofInstant(java.time.Instant.parse(text), java.time.ZoneOffset.UTC); }
        catch (DateTimeParseException ignored) { }
        try { return java.time.OffsetDateTime.parse(text).toLocalDateTime(); }
        catch (DateTimeParseException ignored) { }
        try { return LocalDateTime.parse(text, DateTimeFormatter.ISO_LOCAL_DATE_TIME); }
        catch (DateTimeParseException ignored) { }
        for (DateTimeFormatter format : DATE_FORMATS) {
            try { return LocalDateTime.parse(value, format); }
            catch (DateTimeParseException ignored) { }
        }
        try { return LocalDate.parse(value, DateTimeFormatter.ISO_LOCAL_DATE).atStartOfDay(); }
        catch (DateTimeParseException ignored) { return null; }
    }

    // Selection sort: repeatedly take the smallest remaining value.
    public static void selectionSort(int[] values) {
        if (values == null) return;
        for (int i = 0; i < values.length - 1; i++) {
            int smallest = i;
            for (int j = i + 1; j < values.length; j++)
                if (values[j] < values[smallest]) smallest = j;
            swapInts(values, i, smallest);
        }
    }

    // Bubble sort: swap neighbours until a pass makes no swap.
    public static void bubbleSort(int[] values) {
        if (values == null) return;
        for (int pass = 0; pass < values.length - 1; pass++) {
            boolean swapped = false;
            for (int i = 0; i < values.length - 1 - pass; i++) {
                if (values[i] > values[i + 1]) {
                    swapInts(values, i, i + 1);
                    swapped = true;
                }
            }
            if (!swapped) return;
        }
    }

    // Merge sort on a plain array: split, sort each half, merge.
    public static void mergeSort(int[] values) {
        if (values == null || values.length < 2) return;
        mergeSortInts(values, new int[values.length], 0, values.length - 1);
    }

    // Merges the sort ints.
    private static void mergeSortInts(int[] values, int[] buffer, int low, int high) {
        if (low >= high) return;
        int middle = low + (high - low) / 2;
        mergeSortInts(values, buffer, low, middle);
        mergeSortInts(values, buffer, middle + 1, high);
        for (int i = low; i <= high; i++) buffer[i] = values[i];
        int left = low;
        int right = middle + 1;
        for (int target = low; target <= high; target++) {
            if (left > middle) values[target] = buffer[right++];
            else if (right > high) values[target] = buffer[left++];
            else if (buffer[left] <= buffer[right]) values[target] = buffer[left++];
            else values[target] = buffer[right++];
        }
    }

    // Quick sort on a plain array, middle element as pivot, smaller side first.
    public static void quickSort(int[] values) {
        if (values == null || values.length < 2) return;
        quickSortInts(values, 0, values.length - 1);
    }

    // Updates the quick sort ints.
    private static void quickSortInts(int[] values, int low, int high) {
        while (low < high) {
            int pivotIndex = low + (high - low) / 2;
            swapInts(values, pivotIndex, high);
            int pivot = values[high];
            int boundary = low;
            for (int i = low; i < high; i++) {
                if (values[i] <= pivot) {
                    swapInts(values, i, boundary);
                    boundary++;
                }
            }
            swapInts(values, boundary, high);
            if (boundary - low < high - boundary) {
                quickSortInts(values, low, boundary - 1);
                low = boundary + 1;
            } else {
                quickSortInts(values, boundary + 1, high);
                high = boundary - 1;
            }
        }
    }

    // Heap sort, delegating to the array-based Heap.
    public static void heapSort(int[] values) {
        if (values == null || values.length < 2) return;
        int[] ordered = datastructure.heap.Heap.heapSort(values);
        System.arraycopy(ordered, 0, values, 0, ordered.length);
    }

    // Insertion sort on a plain array.
    public static void insertionSort(int[] values) {
        if (values == null) return;
        for (int i = 1; i < values.length; i++) {
            int key = values[i];
            int j = i - 1;
            while (j >= 0 && values[j] > key) {
                values[j + 1] = values[j];
                j--;
            }
            values[j + 1] = key;
        }
    }

    // Swaps two positions in an int array.
    private static void swapInts(int[] values, int first, int second) {
        int value = values[first];
        values[first] = values[second];
        values[second] = value;
    }
}
