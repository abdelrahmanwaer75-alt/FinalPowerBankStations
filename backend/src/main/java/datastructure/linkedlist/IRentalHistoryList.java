package datastructure.linkedlist;

/** Behaviour of {@link RentalHistoryList}, so collaborators depend on the contract and not the class. */
public interface IRentalHistoryList {

    boolean insert(datastructure.models.RentalRecord p0);
    datastructure.models.RentalRecord search(long p0);
    int count();
    datastructure.models.RentalRecord[] toArray();
    void display();
}
