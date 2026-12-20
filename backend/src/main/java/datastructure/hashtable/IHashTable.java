package datastructure.hashtable;

/** A key-value store addressed by a hash of the key. Two implementations today. */
public interface IHashTable<K, V> {

    V put(K key, V value);

    V get(K key);

    boolean containsKey(K key);

    V remove(K key);

    int size();

    boolean isEmpty();
}
