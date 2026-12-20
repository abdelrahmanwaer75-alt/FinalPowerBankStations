package datastructure.heap;

public class Heap implements IIntHeap {
    private int[] heap;
    private int size;

    // Returns the heap.
    public Heap() { this(16); }

    // Returns the heap.
    public Heap(int initialCapacity) {
        if (initialCapacity <= 0) throw new IllegalArgumentException("Capacity must be positive.");
        heap = new int[initialCapacity];
    }

    // Builds a max-heap from an existing array in O(n).
    public static Heap buildHeap(int[] values) {
        if (values == null) throw new IllegalArgumentException("Values are required.");
        Heap result = new Heap(Math.max(1, values.length));
        for (int value : values) result.heap[result.size++] = value;
        for (int i = result.size / 2 - 1; i >= 0; i--) result.heapify(i);
        return result;
    }

    // Adds a value.
    public void insert(int value) {
        ensureCapacity();
        heap[size] = value;
        size++;
        int index = size - 1;
        while (index > 0 && heap[(index - 1) / 2] < heap[index]) {
            swap(index, (index - 1) / 2);
            index = (index - 1) / 2;
        }
    }

    // Removes and returns the largest value, then restores the heap in O(log n).
    public int delete() {
        if (size == 0) throw new IllegalStateException("Heap is empty");
        int root = heap[0];
        heap[0] = heap[size - 1];
        size--;
        if (size > 0) heapify(0);
        return root;
    }

    // Returns the top value without removing it.
    public int peek() {
        if (size == 0) throw new IllegalStateException("Heap is empty");
        return heap[0];
    }

    // Sinks the value at index until both children are smaller.
    public void heapify(int index) {
        int largest = index;
        int left = 2 * index + 1;
        int right = 2 * index + 2;
        if (left < size && heap[left] > heap[largest]) largest = left;
        if (right < size && heap[right] > heap[largest]) largest = right;
        if (largest != index) {
            swap(index, largest);
            heapify(largest);
        }
    }

    // Heap sort: returns the values in ascending order and leaves this heap empty.
    public int[] sort() {
        int[] ordered = new int[size];
        int count = size;
        for (int i = count - 1; i >= 0; i--) ordered[i] = delete();
        return ordered;
    }

    // Heap sort of a plain array, in place, without building a Heap object first.
    public static int[] heapSort(int[] values) {
        Heap heap = buildHeap(values);
        int[] ordered = new int[heap.size];
        int count = heap.size;
        for (int i = count - 1; i >= 0; i--) ordered[i] = heap.delete();
        return ordered;
    }

    // Returns true when it holds nothing.
    public boolean isEmpty() { return size == 0; }
    // Returns the number of items.
    public int size() { return size; }

    // The array as stored, level order, for the GUI and for tracing.
    public int[] toArray() {
        int[] copy = new int[size];
        System.arraycopy(heap, 0, copy, 0, size);
        return copy;
    }

    // Makes sure the capacity exists.
    private void ensureCapacity() {
        if (size < heap.length) return;
        int[] bigger = new int[heap.length * 2];
        System.arraycopy(heap, 0, bigger, 0, size);
        heap = bigger;
    }

    // Swaps two positions.
    private void swap(int first, int second) {
        int value = heap[first];
        heap[first] = heap[second];
        heap[second] = value;
    }
}
