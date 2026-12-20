package datastructure.hashtable;

public class LinearProbingHashTable<K, V> implements IHashTable<K, V> {
    private static final Object TOMBSTONE = new Object();

    private Object[] keys;
    private Object[] values;
    private boolean[] used;
    private int size;
    private int tombstones;

    // Creates a new LinearProbingHashTable.
    public LinearProbingHashTable() { this(16); }

    // Creates a new LinearProbingHashTable.
    public LinearProbingHashTable(int initialCapacity) {
        if (initialCapacity <= 0) throw new IllegalArgumentException("Capacity must be positive.");
        keys = new Object[initialCapacity];
        values = new Object[initialCapacity];
        used = new boolean[initialCapacity];
    }

    // Returns the hash.
    private int hash(K key, int capacity) {
        int h = key == null ? 0 : key.hashCode();
        h ^= (h >>> 16);
        return Math.floorMod(h, capacity);
    }

    @SuppressWarnings("unchecked")
    // Stores the value under the key.
    public V put(K key, V value) {
        if ((size + tombstones + 1.0) / keys.length > 0.75) rehash();
        int index = hash(key, keys.length);
        int firstFree = -1;
        for (int step = 0; step < keys.length; step++) {
            int slot = (index + step) % keys.length;
            if (keys[slot] == TOMBSTONE) {
                if (firstFree < 0) firstFree = slot;
                continue;
            }
            if (!used[slot]) {
                int target = firstFree >= 0 ? firstFree : slot;
                if (firstFree >= 0) tombstones--;
                keys[target] = key;
                values[target] = value;
                used[target] = true;
                size++;
                return null;
            }
            if (keys[slot] == null ? key == null : keys[slot].equals(key)) {
                V previous = (V) values[slot];
                values[slot] = value;
                return previous;
            }
        }
        if (firstFree >= 0) {
            keys[firstFree] = key;
            values[firstFree] = value;
            used[firstFree] = true;
            tombstones--;
            size++;
            return null;
        }
        throw new IllegalStateException("Hash table is full");
    }

    @SuppressWarnings("unchecked")
    // Returns the value.
    public V get(K key) {
        int index = hash(key, keys.length);
        for (int step = 0; step < keys.length; step++) {
            int slot = (index + step) % keys.length;
            if (!used[slot] && keys[slot] != TOMBSTONE) return null;
            if (used[slot] && (keys[slot] == null ? key == null : keys[slot].equals(key))) return (V) values[slot];
        }
        return null;
    }

    // Returns true when the key is present.
    public boolean containsKey(K key) { return get(key) != null; }

    @SuppressWarnings("unchecked")
    // Removes the entry for the key.
    public V remove(K key) {
        int index = hash(key, keys.length);
        for (int step = 0; step < keys.length; step++) {
            int slot = (index + step) % keys.length;
            if (!used[slot] && keys[slot] != TOMBSTONE) return null;
            if (used[slot] && (keys[slot] == null ? key == null : keys[slot].equals(key))) {
                V previous = (V) values[slot];
                keys[slot] = TOMBSTONE;
                values[slot] = null;
                used[slot] = false;
                tombstones++;
                size--;
                return previous;
            }
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    // Grows the bucket array and reinserts every entry.
    private void rehash() {
        Object[] oldKeys = keys;
        Object[] oldValues = values;
        boolean[] oldUsed = used;
        keys = new Object[oldKeys.length * 2];
        values = new Object[oldKeys.length * 2];
        used = new boolean[oldKeys.length * 2];
        int previous = size;
        size = 0;
        tombstones = 0;
        for (int i = 0; i < oldKeys.length; i++) {
            if (oldUsed[i]) put((K) oldKeys[i], (V) oldValues[i]);
        }
        if (size != previous) throw new IllegalStateException("Rehash lost entries.");
    }

    // Returns the number of items.
    public int size() { return size; }
    // Returns true when it holds nothing.
    public boolean isEmpty() { return size == 0; }
    // Returns the capacity.
    public int capacity() { return keys.length; }
    // Returns the load factor.
    public double loadFactor() { return keys.length == 0 ? 0 : (double) size / keys.length; }
}
