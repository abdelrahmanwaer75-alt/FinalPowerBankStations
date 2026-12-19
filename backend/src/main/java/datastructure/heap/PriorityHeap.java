package datastructure.heap;

import java.util.Comparator;

/**
 * A generic max-heap driven by a comparator, so the same array-based heap serves the project's own
 * priorities: the station with the most free units, the maintenance ticket that has waited longest
 * (pass a reversed comparator for a min-heap), and so on.
 *
 * insert and poll are O(log n), peek is O(1), and the heap never allocates a node per element.
 */
public class PriorityHeap<E> {
    private final Comparator<? super E> comparator;
    private Object[] heap;
    private int size;

    public PriorityHeap(Comparator<? super E> comparator) { this(comparator, 16); }

    public PriorityHeap(Comparator<? super E> comparator, int initialCapacity) {
        if (comparator == null) throw new IllegalArgumentException("A comparator is required.");
        if (initialCapacity <= 0) throw new IllegalArgumentException("Capacity must be positive.");
        this.comparator = comparator;
        this.heap = new Object[initialCapacity];
    }

    /** The smallest comparator value sits at the root: pass a reversed comparator for a min-heap. */
    public void insert(E value) {
        if (value == null) throw new IllegalArgumentException("Null values are not allowed.");
        ensureCapacity();
        heap[size] = value;
        size++;
        int index = size - 1;
        while (index > 0 && greater(index, (index - 1) / 2)) {
            swap(index, (index - 1) / 2);
            index = (index - 1) / 2;
        }
    }

    @SuppressWarnings("unchecked")
    public E peek() {
        if (size == 0) throw new IllegalStateException("Heap is empty");
        return (E) heap[0];
    }

    @SuppressWarnings("unchecked")
    public E poll() {
        if (size == 0) throw new IllegalStateException("Heap is empty");
        E root = (E) heap[0];
        heap[0] = heap[size - 1];
        heap[size - 1] = null;
        size--;
        if (size > 0) sink(0);
        return root;
    }

    /** The best k elements, best first, without disturbing the heap. */
    @SuppressWarnings("unchecked")
    public Object[] top(int k) {
        if (k < 0) throw new IllegalArgumentException("k must not be negative.");
        PriorityHeap<E> copy = new PriorityHeap<>(comparator, Math.max(1, size));
        for (int i = 0; i < size; i++) copy.insert((E) heap[i]);
        int count = Math.min(k, copy.size);
        Object[] result = new Object[count];
        for (int i = 0; i < count; i++) result[i] = copy.poll();
        return result;
    }

    public boolean isEmpty() { return size == 0; }
    public int size() { return size; }

    private void sink(int index) {
        while (true) {
            int left = 2 * index + 1;
            int right = 2 * index + 2;
            int best = index;
            if (left < size && greater(left, best)) best = left;
            if (right < size && greater(right, best)) best = right;
            if (best == index) return;
            swap(index, best);
            index = best;
        }
    }

    @SuppressWarnings("unchecked")
    private boolean greater(int first, int second) {
        return comparator.compare((E) heap[first], (E) heap[second]) > 0;
    }

    private void swap(int first, int second) {
        Object value = heap[first];
        heap[first] = heap[second];
        heap[second] = value;
    }

    private void ensureCapacity() {
        if (size < heap.length) return;
        Object[] bigger = new Object[heap.length * 2];
        System.arraycopy(heap, 0, bigger, 0, size);
        heap = bigger;
    }
}
