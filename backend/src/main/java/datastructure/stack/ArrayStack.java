package datastructure.stack;

import java.util.NoSuchElementException;

public class ArrayStack<E> implements IStack<E> {
    private final Object[] stack;
    private int top = -1;

    // Creates a new ArrayStack.
    public ArrayStack(int maxSize) {
        if (maxSize <= 0) throw new IllegalArgumentException("Stack size must be positive.");
        this.stack = new Object[maxSize];
    }

    // Pushes a value.
    public void push(E value) {
        if (isFull()) throw new IllegalStateException("Stack is full");
        top++;
        stack[top] = value;
    }

    @SuppressWarnings("unchecked")
    // Removes and returns the top item.
    public E pop() {
        if (isEmpty()) throw new NoSuchElementException("Stack is empty");
        E value = (E) stack[top];
        stack[top] = null;
        top--;
        return value;
    }

    @SuppressWarnings("unchecked")
    // Returns the top value without removing it.
    public E peek() {
        if (isEmpty()) throw new NoSuchElementException("Stack is empty");
        return (E) stack[top];
    }

    // Returns true when it holds nothing.
    public boolean isEmpty() { return top == -1; }
    // Returns true if full.
    public boolean isFull() { return top == stack.length - 1; }
    // Returns the number of items.
    public int size() { return top + 1; }
    // Returns the capacity.
    public int capacity() { return stack.length; }

    @SuppressWarnings("unchecked")
    // Top of the stack first, without removing anything.
    public Object[] toArray() {
        Object[] copy = new Object[size()];
        for (int i = 0; i < copy.length; i++) copy[i] = stack[top - i];
        return copy;
    }
}
