package datastructure.heap;

/** A max-heap over plain ints, the array-based one the structures report uses. */
public interface IIntHeap {

    void insert(int value);

    int delete();

    int peek();

    void heapify(int index);

    int[] sort();
}
