package datastructure.queue;

import java.util.NoSuchElementException;

public class LinkedQueue<E> implements IQueue<E> {
    private static final class Node<E> {
        E data;
        Node<E> next;
        // Updates the node.
        Node(E data) { this.data = data; }
    }

    private Node<E> front;
    private Node<E> rear;
    private int size;

    // Adds to the queue by value.
    public void enqueue(E value) {
        Node<E> node = new Node<>(value);
        if (front == null && rear == null) {
            front = node;
            rear = node;
        } else {
            rear.next = node;
            rear = node;
        }
        size++;
    }

    // Removes and returns the front item.
    public E dequeue() {
        if (front == null) throw new NoSuchElementException("Queue is empty");
        E value = front.data;
        front = front.next;
        if (front == null) rear = null;
        size--;
        return value;
    }

    // Returns the top value without removing it.
    public E peek() {
        if (front == null) throw new NoSuchElementException("Queue is empty");
        return front.data;
    }

    // Returns true when it holds nothing.
    public boolean isEmpty() { return front == null; }
    // Returns the number of items.
    public int size() { return size; }

    // Returns the contents as an array.
    public Object[] toArray() {
        Object[] copy = new Object[size];
        int i = 0;
        for (Node<E> node = front; node != null; node = node.next) copy[i++] = node.data;
        return copy;
    }
}
