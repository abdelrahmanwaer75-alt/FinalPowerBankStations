package datastructure.linkedlist;

import datastructure.models.RentalRecord;

public class ActiveRentalList implements IActiveRentalList {
    private ListNode head;
    private ListNode tail;
    private int size;

    // Adds a rental record.
    public boolean insert(RentalRecord rental) {
        if (rental == null || rental.getId() <= 0 || rental.getPowerBankId() <= 0
                || rental.isCompleted() || search(rental.getId()) != null
                || searchByPowerBank(rental.getPowerBankId()) != null) return false;
        ListNode node = new ListNode(rental);
        if (head == null) head = tail = node;
        else { tail.next = node; tail = node; }
        size++;
        return true;
    }

    // Searches for by rental id.
    public RentalRecord search(long rentalId) {
        for (ListNode node = head; node != null; node = node.next) {
            RentalRecord rental = (RentalRecord) node.data;
            if (rental.getId() == rentalId) return rental;
        }
        return null;
    }

    // Searches for the values by customer and power bank.
    public RentalRecord searchByCustomerAndPowerBank(long customerId, long powerBankId) {
        for (ListNode node = head; node != null; node = node.next) {
            RentalRecord rental = (RentalRecord) node.data;
            if (rental.getCustomerId() == customerId && rental.getPowerBankId() == powerBankId) return rental;
        }
        return null;
    }

    // Searches for the values by power bank.
    public RentalRecord searchByPowerBank(long powerBankId) {
        for (ListNode node = head; node != null; node = node.next) {
            RentalRecord rental = (RentalRecord) node.data;
            if (rental.getPowerBankId() == powerBankId) return rental;
        }
        return null;
    }

    // Deletes by rental id.
    public boolean delete(long rentalId) {
        ListNode previous = null;
        ListNode current = head;
        while (current != null) {
            if (((RentalRecord) current.data).getId() == rentalId) {
                if (previous == null) head = current.next;
                else previous.next = current.next;
                if (current == tail) tail = previous;
                if (head == null) tail = null;
                size--;
                return true;
            }
            previous = current;
            current = current.next;
        }
        return false;
    }

    // Returns how many records are stored.
    public int count() { return size; }

    // Returns the contents as an array.
    public RentalRecord[] toArray() {
        RentalRecord[] result = new RentalRecord[size];
        int index = 0;
        for (ListNode node = head; node != null; node = node.next) result[index++] = (RentalRecord) node.data;
        return result;
    }

    // Displays it.
    public void display() {
        if (head == null) { System.out.println("No active rentals."); return; }
        for (ListNode node = head; node != null; node = node.next) System.out.println(node.data);
    }
}
