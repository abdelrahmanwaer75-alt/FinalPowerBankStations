package datastructure.stack;

import java.util.NoSuchElementException;

/**
 * Linked-list stack from Lab 4: the first node is the top, push links the new node in front of it,
 * pop moves the top pointer to the next node. There is no maximum size and both operations are O(1).
 */
public class LinkedStack<E> {
    private static final class Node<E> {
        E data;
        Node<E> next;
        Node(E data) { this.data = data; }
    }

    private Node<E> top;
    private int size;

    public void push(E value) {
        Node<E> node = new Node<>(value);
        node.next = top;
        top = node;
        size++;
    }

    public E pop() {
        if (top == null) throw new NoSuchElementException("Stack is empty");
        E value = top.data;
        top = top.next;
        size--;
        return value;
    }

    public E peek() {
        if (top == null) throw new NoSuchElementException("Stack is empty");
        return top.data;
    }

    public boolean isEmpty() { return top == null; }
    public int size() { return size; }

    /** Top of the stack first, without removing anything. */
    public Object[] toArray() {
        Object[] copy = new Object[size];
        int i = 0;
        for (Node<E> current = top; current != null; current = current.next) copy[i++] = current.data;
        return copy;
    }
}
