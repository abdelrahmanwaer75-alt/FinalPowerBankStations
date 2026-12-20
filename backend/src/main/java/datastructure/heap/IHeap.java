package datastructure.heap;

/** A heap that hands back the extreme element first, as its comparator defines it. */
public interface IHeap<E> {

    void insert(E value);

    E peek();

    E poll();

    Object[] top(int k);

    boolean isEmpty();

    int size();
}
