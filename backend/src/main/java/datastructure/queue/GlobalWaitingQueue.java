package datastructure.queue;

import datastructure.models.PowerBank;
import datastructure.models.WaitingRequest;

public class GlobalWaitingQueue implements IGlobalWaitingQueue {
    private QueueNode front;
    private QueueNode rear;
    private int size;

    // Adds to the queue a waiting request.
    public boolean enqueue(WaitingRequest request) {
        if (request == null || request.getRequestId() <= 0 || request.getCustomerId() <= 0
                || request.getPreferredStationId() <= 0 || !"WAITING".equals(request.getStatus())
                || search(request.getRequestId()) != null
                || searchByCustomerAndStation(request.getCustomerId(), request.getPreferredStationId()) != null) return false;
        QueueNode node = new QueueNode(request);
        if (rear == null) front = rear = node;
        else { rear.next = node; rear = node; }
        size++;
        return true;
    }

    // Removes and returns the front item.
    public WaitingRequest dequeue() {
        if (front == null) return null;
        QueueNode node = front;
        front = front.next;
        if (front == null) rear = null;
        size--;
        return (WaitingRequest) node.data;
    }

    // Removes and returns the front item.
    public WaitingRequest dequeue(PowerBank availableBank) {
        return processNext(availableBank);
    }

    // Returns the top value without removing it.
    public WaitingRequest peek() { return front == null ? null : (WaitingRequest) front.data; }
    // Returns true when it holds nothing.
    public boolean isEmpty() { return front == null; }
    // Returns how many records are stored.
    public int count() { return size; }

    // Searches for by request id.
    public WaitingRequest search(long requestId) {
        for (QueueNode node = front; node != null; node = node.next) {
            WaitingRequest request = (WaitingRequest) node.data;
            if (request.getRequestId() == requestId) return request;
        }
        return null;
    }

    // Searches for the values by customer id.
    public WaitingRequest searchByCustomerId(long customerId) {
        for (QueueNode node = front; node != null; node = node.next) {
            WaitingRequest request = (WaitingRequest) node.data;
            if (request.getCustomerId() == customerId && "WAITING".equals(request.getStatus())) return request;
        }
        return null;
    }

    // Searches for the values by customer and station.
    public WaitingRequest searchByCustomerAndStation(long customerId, long stationId) {
        for (QueueNode node = front; node != null; node = node.next) {
            WaitingRequest request = (WaitingRequest) node.data;
            if (request.getCustomerId() == customerId && request.getPreferredStationId() == stationId
                    && "WAITING".equals(request.getStatus())) return request;
        }
        return null;
    }

    // Cancels the request.
    public boolean cancelRequest(long requestId) {
        QueueNode previous = null;
        QueueNode current = front;
        while (current != null) {
            WaitingRequest request = (WaitingRequest) current.data;
            if (request.getRequestId() == requestId && "WAITING".equals(request.getStatus())) {
                unlink(previous, current);
                request.setStatus("CANCELLED");
                return true;
            }
            previous = current;
            current = current.next;
        }
        return false;
    }

    // Removes a selected request while preserving its persisted status for the caller to update.
    public boolean removeRequest(long requestId) {
        QueueNode previous = null;
        QueueNode current = front;
        while (current != null) {
            WaitingRequest request = (WaitingRequest) current.data;
            if (request.getRequestId() == requestId) {
                unlink(previous, current);
                return true;
            }
            previous = current;
            current = current.next;
        }
        return false;
    }

    // Returns the oldest still-waiting customer whose preferred station matches this unit.
    public WaitingRequest findNextEligible(PowerBank bank) {
        if (bank == null || !"AVAILABLE".equals(bank.getStatus())) return null;
        for (QueueNode node = front; node != null; node = node.next) {
            WaitingRequest request = (WaitingRequest) node.data;
            if ("WAITING".equals(request.getStatus()) && request.getPreferredStationId() == bank.getStationId()) return request;
        }
        return null;
    }

    // Removes and assigns the oldest eligible customer.
    public WaitingRequest processNext(PowerBank bank) {
        WaitingRequest request = takeNextEligible(bank);
        if (request != null) bank.setStatus("RESERVED");
        return request;
    }

    // Removes the oldest eligible request but leaves inventory transitions to the service layer.
    public WaitingRequest takeNextEligible(PowerBank bank) {
        if (bank == null || !"AVAILABLE".equals(bank.getStatus())) return null;
        QueueNode previous = null;
        QueueNode current = front;
        while (current != null) {
            WaitingRequest request = (WaitingRequest) current.data;
            if ("WAITING".equals(request.getStatus()) && request.getPreferredStationId() == bank.getStationId()) {
                unlink(previous, current);
                request.assign(bank.getId());
                return request;
            }
            previous = current;
            current = current.next;
        }
        return null;
    }

    // Returns the contents as an array.
    public WaitingRequest[] toArray() {
        WaitingRequest[] result = new WaitingRequest[size];
        int index = 0;
        for (QueueNode node = front; node != null; node = node.next) result[index++] = (WaitingRequest) node.data;
        return result;
    }

    // Displays it.
    public void display() {
        if (isEmpty()) { System.out.println("No customers are waiting."); return; }
        int position = 1;
        for (QueueNode node = front; node != null; node = node.next)
            System.out.println(position++ + ". " + node.data);
    }

    // Updates the unlink.
    private void unlink(QueueNode previous, QueueNode current) {
        if (previous == null) front = current.next;
        else previous.next = current.next;
        if (current == rear) rear = previous;
        size--;
    }
}
