package datastructure.queue;

/** Behaviour of {@link ReservationQueue}, so collaborators depend on the contract and not the class. */
public interface IReservationQueue {

    boolean isEmpty();
    boolean enqueue(datastructure.models.Reservation p0);
    datastructure.models.Reservation dequeue();
    datastructure.models.Reservation peek();
    datastructure.models.Reservation findByPowerBank(long p0, long p1);
    boolean removeById(long p0);
    int count();
    datastructure.models.Reservation[] toArray();
    void display();
}
