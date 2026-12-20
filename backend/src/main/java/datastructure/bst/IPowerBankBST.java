package datastructure.bst;

/** Behaviour of {@link PowerBankBST}, so collaborators depend on the contract and not the class. */
public interface IPowerBankBST {

    boolean insert(datastructure.models.PowerBank p0);
    void buildFromSorted(datastructure.models.PowerBank[] p0);
    datastructure.models.PowerBank search(long p0);
    boolean update(long p0, datastructure.models.PowerBank p1);
    boolean delete(long p0);
    void displayInOrder();
    datastructure.models.PowerBank[] inOrderTraversal();
    datastructure.models.PowerBank findAvailable(long p0);
    datastructure.models.PowerBank findAvailable();
    void copyToArray(datastructure.models.PowerBank[] p0, int[] p1);
    int count();
    boolean insertRecursive(datastructure.models.PowerBank p0);
    boolean containsRecursive(long p0);
    datastructure.models.PowerBank minimum();
    datastructure.models.PowerBank maximum();
    int height();
    int countLeaves();
    long sumOfIds();
    datastructure.models.PowerBank[] breadthFirst();
    datastructure.models.PowerBank[] preOrder();
    datastructure.models.PowerBank[] postOrder();
    datastructure.models.PowerBank[] rangeQuery(long p0, long p1);
}
