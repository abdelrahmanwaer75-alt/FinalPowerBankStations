package datastructure.hashtable;

/** One entry in a chaining bucket: the key, its value, and the next entry in the same bucket. */
public class HashNode<K, V> {
    private final K key;
    private V value;
    private HashNode<K, V> next;

    public HashNode(K key, V value) {
        this.key = key;
        this.value = value;
    }

    public K getKey() { return key; }
    public V getValue() { return value; }
    public void setValue(V value) { this.value = value; }
    public HashNode<K, V> getNext() { return next; }
    public void setNext(HashNode<K, V> next) { this.next = next; }
}
