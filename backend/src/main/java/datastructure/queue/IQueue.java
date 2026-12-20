package datastructure.queue;

/** First in, first out. */
public interface IQueue<E> {

    void enqueue(E value);

    E dequeue();

    E peek();

    boolean isEmpty();

    int size();

    Object[] toArray();
}
