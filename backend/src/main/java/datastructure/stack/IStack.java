package datastructure.stack;

/** Last in, first out. Two implementations: one on an array, one on a linked chain. */
public interface IStack<E> {

    void push(E value);

    E pop();

    E peek();

    boolean isEmpty();

    int size();

    Object[] toArray();
}
