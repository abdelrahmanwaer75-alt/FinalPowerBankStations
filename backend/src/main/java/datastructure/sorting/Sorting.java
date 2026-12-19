package datastructure.sorting;

import datastructure.models.PowerBank;
import datastructure.models.Station;
import datastructure.models.Reservation;
import datastructure.models.RentalRecord;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

/**
 * The course's sorting algorithms, all hand written: insertion, selection, bubble, merge, quick and
 * heap sort. Each is used where its properties fit: insertion for short, nearly sorted, bounded
 * lists; merge for the rental history, which grows without limit and must stay stable; quick for
 * the device inventory, where ids are unique so stability does not matter; selection and bubble are
 * kept for the GUI's sorting comparison, which is what the labs ask students to be able to trace.
 */
public final class Sorting {
    private static final DateTimeFormatter[] DATE_FORMATS = {
            DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss"),
            DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm"),
            DateTimeFormatter.ISO_LOCAL_DATE_TIME
    };

    private Sorting() { }

    /** Quick sort: ids are unique, so stability is not needed and the average case is fastest. */
    public static void sortPowerBanksById(PowerBank[] array) {
        if (array == null || array.length < 2) return;
        quickSortPowerBanks(array, 0, array.length - 1);
    }

    private static void quickSortPowerBanks(PowerBank[] array, int low, int high) {
        while (low < high) {
            int pivot = partitionPowerBanks(array, low, high);
            // Recurse into the smaller side first so the stack depth stays O(log n).
            if (pivot - low < high - pivot) {
                quickSortPowerBanks(array, low, pivot - 1);
                low = pivot + 1;
            } else {
                quickSortPowerBanks(array, pivot + 1, high);
                high = pivot - 1;
            }
        }
    }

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

    private static void swapPowerBanks(PowerBank[] array, int first, int second) {
        PowerBank value = array[first];
        array[first] = array[second];
        array[second] = value;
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

    /**
     * Merge sort: the rental history is the one list that grows without limit, so it gets
     * O(n log n) in every case, and merge sort is stable, which keeps two rentals that started at
     * the same moment in the order they arrived.
     */
    public static void sortRentalsByDate(RentalRecord[] array) {
        if (array == null || array.length < 2) return;
        mergeSortRentals(array, new RentalRecord[array.length], 0, array.length - 1);
    }

    private static void mergeSortRentals(RentalRecord[] array, RentalRecord[] buffer, int low, int high) {
        if (low >= high) return;
        int middle = low + (high - low) / 2;
        mergeSortRentals(array, buffer, low, middle);
        mergeSortRentals(array, buffer, middle + 1, high);
        mergeRentals(array, buffer, low, middle, high);
    }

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

    // ---------------------------------------------------------------- lab algorithms on int[]

    /** Selection sort: repeatedly take the smallest remaining value. O(n^2) in every case. */
    public static void selectionSort(int[] values) {
        if (values == null) return;
        for (int i = 0; i < values.length - 1; i++) {
            int smallest = i;
            for (int j = i + 1; j < values.length; j++)
                if (values[j] < values[smallest]) smallest = j;
            swapInts(values, i, smallest);
        }
    }

    /** Bubble sort: swap neighbours until a pass makes no swap. O(n) on already sorted input. */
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

    /** Merge sort on a plain array: split, sort each half, merge. Stable, O(n log n) always. */
    public static void mergeSort(int[] values) {
        if (values == null || values.length < 2) return;
        mergeSortInts(values, new int[values.length], 0, values.length - 1);
    }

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

    /** Quick sort on a plain array, middle element as pivot, smaller side first. */
    public static void quickSort(int[] values) {
        if (values == null || values.length < 2) return;
        quickSortInts(values, 0, values.length - 1);
    }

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

    /** Heap sort, delegating to the array-based Heap of Lecture 07 and Lab 8. */
    public static void heapSort(int[] values) {
        if (values == null || values.length < 2) return;
        int[] ordered = datastructure.heap.Heap.heapSort(values);
        System.arraycopy(ordered, 0, values, 0, ordered.length);
    }

    /** Insertion sort on a plain array, the version the lecture traces on the board. */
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

    private static void swapInts(int[] values, int first, int second) {
        int value = values[first];
        values[first] = values[second];
        values[second] = value;
    }
}
