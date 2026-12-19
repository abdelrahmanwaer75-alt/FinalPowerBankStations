package datastructure.stack;

import java.util.NoSuchElementException;

/**
 * Array-based stack, written the way Lab 3 and Lab 4 build it: one array, one top index that
 * starts at -1, push moves top up before storing, pop reads the value before moving top down.
 * LIFO. push, pop, peek and isEmpty are all O(1).
 */
public class ArrayStack<E> {
    private final Object[] stack;
    private int top = -1;

    public ArrayStack(int maxSize) {
        if (maxSize <= 0) throw new IllegalArgumentException("Stack size must be positive.");
        this.stack = new Object[maxSize];
    }

    /** Pushes a value. The stack reports a full stack instead of overwriting the top element. */
    public void push(E value) {
        if (isFull()) throw new IllegalStateException("Stack is full");
        top++;
        stack[top] = value;
    }

    @SuppressWarnings("unchecked")
    public E pop() {
        if (isEmpty()) throw new NoSuchElementException("Stack is empty");
        E value = (E) stack[top];
        stack[top] = null;
        top--;
        return value;
    }

    @SuppressWarnings("unchecked")
    public E peek() {
        if (isEmpty()) throw new NoSuchElementException("Stack is empty");
        return (E) stack[top];
    }

    public boolean isEmpty() { return top == -1; }
    public boolean isFull() { return top == stack.length - 1; }
    public int size() { return top + 1; }
    public int capacity() { return stack.length; }

    /** Top of the stack first, without removing anything. */
    @SuppressWarnings("unchecked")
    public Object[] toArray() {
        Object[] copy = new Object[size()];
        for (int i = 0; i < copy.length; i++) copy[i] = stack[top - i];
        return copy;
    }
}
