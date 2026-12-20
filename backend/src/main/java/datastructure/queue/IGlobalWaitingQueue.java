package datastructure.queue;

/** Behaviour of {@link GlobalWaitingQueue}, so collaborators depend on the contract and not the class. */
public interface IGlobalWaitingQueue {

    boolean enqueue(datastructure.models.WaitingRequest p0);
    datastructure.models.WaitingRequest dequeue();
    datastructure.models.WaitingRequest dequeue(datastructure.models.PowerBank p0);
    datastructure.models.WaitingRequest peek();
    boolean isEmpty();
    int count();
    datastructure.models.WaitingRequest search(long p0);
    datastructure.models.WaitingRequest searchByCustomerId(long p0);
    datastructure.models.WaitingRequest searchByCustomerAndStation(long p0, long p1);
    boolean cancelRequest(long p0);
    boolean removeRequest(long p0);
    datastructure.models.WaitingRequest findNextEligible(datastructure.models.PowerBank p0);
    datastructure.models.WaitingRequest processNext(datastructure.models.PowerBank p0);
    datastructure.models.WaitingRequest takeNextEligible(datastructure.models.PowerBank p0);
    datastructure.models.WaitingRequest[] toArray();
    void display();
}
