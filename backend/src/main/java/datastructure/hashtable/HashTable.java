package datastructure.hashtable;

/**
 * Hash table with separate chaining, built from Lecture 06.
 *
 * The lecture's rules are all here: a hash function turns a key into a bucket index, every bucket
 * is a linked list of entries that collided, the load factor is entries / buckets, and when the
 * load factor passes 0.75 the table doubles its bucket array and reinserts every entry, because the
 * index depends on the number of buckets.
 *
 * Average cost of put, get and remove is O(1); worst case is O(n) when every key lands in one
 * bucket. It keeps no order, which is exactly the limitation the lecture names: no minimum, no
 * maximum, no sorted output.
 */
public class HashTable<K, V> {
    private static final double DEFAULT_LOAD_FACTOR = 0.75;

    private HashNode<K, V>[] buckets;
    private int size;
    private int collisions;
    private int rehashes;
    private final double loadFactorLimit;

    @SuppressWarnings("unchecked")
    public HashTable() {
        this(16, DEFAULT_LOAD_FACTOR);
    }

    @SuppressWarnings("unchecked")
    public HashTable(int initialCapacity, double loadFactorLimit) {
        if (initialCapacity <= 0) throw new IllegalArgumentException("Capacity must be positive.");
        if (loadFactorLimit <= 0 || loadFactorLimit >= 1) throw new IllegalArgumentException("Load factor must be between 0 and 1.");
        this.buckets = (HashNode<K, V>[]) new HashNode[initialCapacity];
        this.loadFactorLimit = loadFactorLimit;
    }

    /** H(key) = key's own hash folded into the bucket range. */
    public int indexFor(K key) {
        int h = key == null ? 0 : key.hashCode();
        h ^= (h >>> 16);
        return Math.floorMod(h, buckets.length);
    }

    public V put(K key, V value) {
        int index = indexFor(key);
        HashNode<K, V> node = buckets[index];
        if (node != null) collisions++;
        while (node != null) {
            if (sameKey(node.getKey(), key)) {
                V previous = node.getValue();
                node.setValue(value);
                return previous;
            }
            node = node.getNext();
        }
        HashNode<K, V> added = new HashNode<>(key, value);
        added.setNext(buckets[index]);
        buckets[index] = added;
        size++;
        if (loadFactor() > loadFactorLimit) rehash();
        return null;
    }

    public V get(K key) {
        for (HashNode<K, V> node = buckets[indexFor(key)]; node != null; node = node.getNext())
            if (sameKey(node.getKey(), key)) return node.getValue();
        return null;
    }

    public boolean containsKey(K key) {
        for (HashNode<K, V> node = buckets[indexFor(key)]; node != null; node = node.getNext())
            if (sameKey(node.getKey(), key)) return true;
        return false;
    }

    public V remove(K key) {
        int index = indexFor(key);
        HashNode<K, V> previous = null;
        for (HashNode<K, V> node = buckets[index]; node != null; node = node.getNext()) {
            if (sameKey(node.getKey(), key)) {
                if (previous == null) buckets[index] = node.getNext();
                else previous.setNext(node.getNext());
                size--;
                return node.getValue();
            }
            previous = node;
        }
        return null;
    }

    /** Doubles the bucket array and reinserts every entry, as the lecture describes. */
    @SuppressWarnings("unchecked")
    private void rehash() {
        HashNode<K, V>[] old = buckets;
        buckets = (HashNode<K, V>[]) new HashNode[old.length * 2];
        int previousSize = size;
        size = 0;
        collisions = 0;
        for (HashNode<K, V> head : old) {
            for (HashNode<K, V> node = head; node != null; node = node.getNext()) {
                int index = indexFor(node.getKey());
                HashNode<K, V> copy = new HashNode<>(node.getKey(), node.getValue());
                copy.setNext(buckets[index]);
                buckets[index] = copy;
                size++;
            }
        }
        rehashes++;
        if (size != previousSize) throw new IllegalStateException("Rehash lost entries.");
    }

    public int size() { return size; }
    public boolean isEmpty() { return size == 0; }
    public int bucketCount() { return buckets.length; }
    public double loadFactor() { return buckets.length == 0 ? 0 : (double) size / buckets.length; }
    public int collisions() { return collisions; }
    public int rehashes() { return rehashes; }

    /** Length of the longest chain, the number worth watching when the hash function is poor. */
    public int longestChain() {
        int longest = 0;
        for (HashNode<K, V> head : buckets) {
            int length = 0;
            for (HashNode<K, V> node = head; node != null; node = node.getNext()) length++;
            if (length > longest) longest = length;
        }
        return longest;
    }

    public K[] keys() {
        Object[] result = new Object[size];
        int i = 0;
        for (HashNode<K, V> head : buckets)
            for (HashNode<K, V> node = head; node != null; node = node.getNext()) result[i++] = node.getKey();
        @SuppressWarnings("unchecked")
        K[] typed = (K[]) result;
        return typed;
    }

    public void clear() {
        for (int i = 0; i < buckets.length; i++) buckets[i] = null;
        size = 0;
        collisions = 0;
    }

    private static boolean sameKey(Object left, Object right) {
        return left == null ? right == null : left.equals(right);
    }
}
