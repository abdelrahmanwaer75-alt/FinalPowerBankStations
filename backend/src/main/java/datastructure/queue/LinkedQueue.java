package datastructure.queue;

import java.util.NoSuchElementException;

/**
 * Generic linked queue from Lab 4: front points at the node to remove, rear at the node to add.
 * enqueue and dequeue are O(1) and the queue has no maximum size. BFS uses it, because breadth
 * first means "visit this level, then the next", which is exactly FIFO order.
 */
public class LinkedQueue<E> {
    private static final class Node<E> {
        E data;
        Node<E> next;
        Node(E data) { this.data = data; }
    }

    private Node<E> front;
    private Node<E> rear;
    private int size;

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

    public E dequeue() {
        if (front == null) throw new NoSuchElementException("Queue is empty");
        E value = front.data;
        front = front.next;
        if (front == null) rear = null;
        size--;
        return value;
    }

    public E peek() {
        if (front == null) throw new NoSuchElementException("Queue is empty");
        return front.data;
    }

    public boolean isEmpty() { return front == null; }
    public int size() { return size; }

    public Object[] toArray() {
        Object[] copy = new Object[size];
        int i = 0;
        for (Node<E> node = front; node != null; node = node.next) copy[i++] = node.data;
        return copy;
    }
}
