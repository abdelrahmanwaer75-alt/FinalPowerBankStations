package datastructure.stack;

import java.util.NoSuchElementException;

public class LinkedStack<E> implements IStack<E> {
    private static final class Node<E> {
        E data;
        Node<E> next;
        // Updates the node.
        Node(E data) { this.data = data; }
    }

    private Node<E> top;
    private int size;

    // Pushes by value.
    public void push(E value) {
        Node<E> node = new Node<>(value);
        node.next = top;
        top = node;
        size++;
    }

    // Removes and returns the top item.
    public E pop() {
        if (top == null) throw new NoSuchElementException("Stack is empty");
        E value = top.data;
        top = top.next;
        size--;
        return value;
    }

    // Returns the top value without removing it.
    public E peek() {
        if (top == null) throw new NoSuchElementException("Stack is empty");
        return top.data;
    }

    // Returns true when it holds nothing.
    public boolean isEmpty() { return top == null; }
    // Returns the number of items.
    public int size() { return size; }

    // Top of the stack first, without removing anything.
    public Object[] toArray() {
        Object[] copy = new Object[size];
        int i = 0;
        for (Node<E> current = top; current != null; current = current.next) copy[i++] = current.data;
        return copy;
    }
}
