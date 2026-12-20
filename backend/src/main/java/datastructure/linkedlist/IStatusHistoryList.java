package datastructure.linkedlist;

/** Behaviour of {@link StatusHistoryList}, so collaborators depend on the contract and not the class. */
public interface IStatusHistoryList {

    boolean insert(datastructure.models.StatusHistory p0);
    datastructure.models.StatusHistory search(long p0);
    datastructure.models.StatusHistory searchLatestByPowerBankId(long p0);
    datastructure.models.StatusHistory[] searchByPowerBankId(long p0);
    int count();
    datastructure.models.StatusHistory[] toArray();
    void display();
}
