package datastructure.hashtable;

public class HashNode<K, V> {
    private final K key;
    private V value;
    private HashNode<K, V> next;

    // Creates a new HashNode.
    public HashNode(K key, V value) {
        this.key = key;
        this.value = value;
    }

    // Returns the key.
    public K getKey() { return key; }
    // Returns the value.
    public V getValue() { return value; }
    // Sets the value.
    public void setValue(V value) { this.value = value; }
    // Returns the next.
    public HashNode<K, V> getNext() { return next; }
    // Sets the next.
    public void setNext(HashNode<K, V> next) { this.next = next; }
}
