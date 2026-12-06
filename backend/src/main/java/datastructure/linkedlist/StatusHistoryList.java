package datastructure.linkedlist;

import datastructure.models.StatusHistory;

public class StatusHistoryList {
    private ListNode head;
    private ListNode tail;
    private int size;

    public void insert(StatusHistory history) {
        if (history == null) return;
        ListNode node = new ListNode(history);
        if (head == null) head = tail = node;
        else { tail.next = node; tail = node; }
        size++;
    }

    /** Returns the latest recorded status event for this PowerBank, or null. */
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

    /** Returns every status change for this device, in insertion/time order. */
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

    public int count() { return size; }

    public StatusHistory[] toArray() {
        StatusHistory[] result = new StatusHistory[size];
        int index = 0;
        for (ListNode node = head; node != null; node = node.next)
            result[index++] = (StatusHistory) node.data;
        return result;
    }

    public void display() {
        if (head == null) { System.out.println("No status history found."); return; }
        ListNode current = head;
        while (current != null) {
            System.out.println(current.data);
            current = current.next;
        }
    }
}
