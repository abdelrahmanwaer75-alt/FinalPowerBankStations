package datastructure.linkedlist;

/** Behaviour of {@link ActiveRentalList}, so collaborators depend on the contract and not the class. */
public interface IActiveRentalList {

    boolean insert(datastructure.models.RentalRecord p0);
    datastructure.models.RentalRecord search(long p0);
    datastructure.models.RentalRecord searchByCustomerAndPowerBank(long p0, long p1);
    datastructure.models.RentalRecord searchByPowerBank(long p0);
    boolean delete(long p0);
    int count();
    datastructure.models.RentalRecord[] toArray();
    void display();
}
