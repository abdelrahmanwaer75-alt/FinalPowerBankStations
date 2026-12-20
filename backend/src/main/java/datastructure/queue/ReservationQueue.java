package datastructure.queue;

import datastructure.models.Reservation;

public class ReservationQueue implements IReservationQueue {
    private QueueNode front;
    private QueueNode rear;
    private int size;

    // Returns true when it holds nothing.
    public boolean isEmpty() { return front == null; }

    // Adds to the queue a reservation.
    public boolean enqueue(Reservation reservation) {
        if (reservation == null || reservation.getId() <= 0 || containsId(reservation.getId())) return false;
        QueueNode node = new QueueNode(reservation);
        if (isEmpty()) front = rear = node;
        else {
            rear.next = node;
            rear = node;
        }
        size++;
        return true;
    }

    // Removes and returns the front item.
    public Reservation dequeue() {
        if (isEmpty()) return null;
        Reservation result = (Reservation) front.data;
        front = front.next;
        if (front == null) rear = null;
        size--;
        return result;
    }

    // Returns the top value without removing it.
    public Reservation peek() {
        return isEmpty() ? null : (Reservation) front.data;
    }

    // Finds the values by power bank.
    public Reservation findByPowerBank(long customerId, long powerBankId) {
        QueueNode current = front;
        while (current != null) {
            Reservation reservation = (Reservation) current.data;
            if (reservation.getCustomerId() == customerId
                    && reservation.getPowerBankId() == powerBankId
                    && "PENDING".equals(reservation.getStatus())) return reservation;
            current = current.next;
        }
        return null;
    }

    // Removes the values by id.
    public boolean removeById(long reservationId) {
        if (front == null) return false;
        if (((Reservation) front.data).getId() == reservationId) {
            dequeue();
            return true;
        }
        QueueNode previous = front;
        QueueNode current = front.next;
        while (current != null) {
            Reservation reservation = (Reservation) current.data;
            if (reservation.getId() == reservationId) {
                previous.next = current.next;
                if (current == rear) rear = previous;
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
    public Reservation[] toArray() {
        Reservation[] result = new Reservation[count()];
        QueueNode current = front;
        int i = 0;
        while (current != null) {
            result[i++] = (Reservation) current.data;
            current = current.next;
        }
        return result;
    }

    // Displays it.
    public void display() {
        if (isEmpty()) {
            System.out.println("No reservations in queue.");
            return;
        }
        QueueNode current = front;
        while (current != null) {
            System.out.println(current.data);
            current = current.next;
        }
    }

    // Returns true if id.
    private boolean containsId(long reservationId) {
        for (QueueNode current = front; current != null; current = current.next)
            if (((Reservation) current.data).getId() == reservationId) return true;
        return false;
    }
}
