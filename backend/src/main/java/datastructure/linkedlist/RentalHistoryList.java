package datastructure.linkedlist;

import datastructure.models.RentalRecord;

public class RentalHistoryList implements IRentalHistoryList {
    private ListNode head;
    private ListNode tail;
    private int size;

    // Adds a rental record.
    public boolean insert(RentalRecord record) {
        if (record == null || record.getId() <= 0 || record.getPowerBankId() <= 0
                || !record.isCompleted() || search(record.getId()) != null) return false;
        ListNode node = new ListNode(record);
        if (head == null) head = tail = node;
        else { tail.next = node; tail = node; }
        size++;
        return true;
    }

    // Finds the power bank with this id.
    public RentalRecord search(long id) {
        ListNode current = head;
        while (current != null) {
            RentalRecord record = (RentalRecord) current.data;
            if (record.getId() == id) return record;
            current = current.next;
        }
        return null;
    }

    // Returns how many records are stored.
    public int count() { return size; }

    // Returns the contents as an array.
    public RentalRecord[] toArray() {
        RentalRecord[] result = new RentalRecord[count()];
        ListNode current = head;
        int i = 0;
        while (current != null) {
            result[i++] = (RentalRecord) current.data;
            current = current.next;
        }
        return result;
    }

    // Displays it.
    public void display() {
        if (head == null) { System.out.println("No rental records found."); return; }
        ListNode current = head;
        while (current != null) {
            System.out.println(current.data);
            current = current.next;
        }
    }
}
