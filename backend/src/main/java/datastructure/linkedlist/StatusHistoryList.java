package datastructure.linkedlist;

import datastructure.models.StatusHistory;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

public class StatusHistoryList implements IStatusHistoryList {
    private static final DateTimeFormatter[] DATE_FORMATS = {
            DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss"),
            DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm"),
            DateTimeFormatter.ISO_LOCAL_DATE_TIME
    };
    private ListNode head;
    private ListNode tail;
    private int size;

    // Adds a status history.
    public boolean insert(StatusHistory history) {
        if (history == null || history.getPowerBankId() <= 0) return false;
        ListNode node = new ListNode(history);
        if (head == null) { head = tail = node; size++; return true; }
        ListNode previous = null;
        ListNode current = head;
        while (current != null && compareDates(((StatusHistory) current.data).getChangeDate(), history.getChangeDate()) <= 0) {
            previous = current;
            current = current.next;
        }
        if (previous == null) { node.next = head; head = node; }
        else { previous.next = node; node.next = current; }
        if (current == null) tail = node;
        size++;
        return true;
    }

    // Returns the latest recorded status event for this PowerBank, or null.
    public StatusHistory search(long powerBankId) {
        StatusHistory latest = null;
        ListNode current = head;
        while (current != null) {
            StatusHistory item = (StatusHistory) current.data;
            if (item.getPowerBankId() == powerBankId) latest = item;
            current = current.next;
        }
        return latest;
    }

    // Returns the newest event for one power bank.
    public StatusHistory searchLatestByPowerBankId(long powerBankId) { return search(powerBankId); }

    // Returns every status change for this device, in insertion/time order.
    public StatusHistory[] searchByPowerBankId(long powerBankId) {
        int matches = 0;
        for (ListNode node = head; node != null; node = node.next)
            if (((StatusHistory) node.data).getPowerBankId() == powerBankId) matches++;
        StatusHistory[] result = new StatusHistory[matches];
        int index = 0;
        for (ListNode node = head; node != null; node = node.next) {
            StatusHistory item = (StatusHistory) node.data;
            if (item.getPowerBankId() == powerBankId) result[index++] = item;
        }
        return result;
    }

    // Returns how many records are stored.
    public int count() { return size; }

    // Returns the contents as an array.
    public StatusHistory[] toArray() {
        StatusHistory[] result = new StatusHistory[size];
        int index = 0;
        for (ListNode node = head; node != null; node = node.next)
            result[index++] = (StatusHistory) node.data;
        return result;
    }

    // Displays it.
    public void display() {
        if (head == null) { System.out.println("No status history found."); return; }
        ListNode current = head;
        while (current != null) {
            System.out.println(current.data);
            current = current.next;
        }
    }

    // Returns the compare dates.
    private static int compareDates(String left, String right) {
        LocalDateTime leftDate = parseDate(left);
        LocalDateTime rightDate = parseDate(right);
        if (leftDate != null && rightDate != null) return leftDate.compareTo(rightDate);
        if (leftDate != null) return -1;
        if (rightDate != null) return 1;
        if (left == null) return right == null ? 0 : -1;
        if (right == null) return 1;
        return left.compareTo(right);
    }

    // Parses the date.
    private static LocalDateTime parseDate(String value) {
        if (value == null) return null;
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
