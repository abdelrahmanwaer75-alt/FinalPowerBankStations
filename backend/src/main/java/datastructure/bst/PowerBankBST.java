package datastructure.bst;

import datastructure.models.PowerBank;

public class PowerBankBST {
    private TreeNode root;

    public boolean insert(PowerBank bank) {
        if (bank == null || bank.getId() <= 0) return false;
        if (root == null) {
            root = new TreeNode(bank);
            return true;
        }
        TreeNode current = root;
        while (true) {
            if (bank.getId() == current.data.getId()) return false;
            if (bank.getId() < current.data.getId()) {
                if (current.left == null) { current.left = new TreeNode(bank); return true; }
                current = current.left;
            } else {
                if (current.right == null) { current.right = new TreeNode(bank); return true; }
                current = current.right;
            }
        }
    }

    /** Rebuilds the tree from a PowerBank array already sorted by ID in O(n). */
    public void buildFromSorted(PowerBank[] banks) {
        if (banks == null) { root = null; return; }
        if (banks.length > 0 && (banks[0] == null || banks[0].getId() <= 0)) {
            throw new IllegalArgumentException("PowerBanks must be non-null and strictly sorted by ID.");
        }
        for (int i = 1; i < banks.length; i++) {
            if (banks[i - 1] == null || banks[i] == null || banks[i].getId() <= 0
                    || banks[i - 1].getId() >= banks[i].getId()) {
                throw new IllegalArgumentException("PowerBanks must be non-null and strictly sorted by ID.");
            }
        }
        root = buildBalanced(banks, 0, banks.length - 1);
    }

    private TreeNode buildBalanced(PowerBank[] banks, int first, int last) {
        if (first > last) return null;
        int middle = first + (last - first) / 2;
        TreeNode node = new TreeNode(banks[middle]);
        node.left = buildBalanced(banks, first, middle - 1);
        node.right = buildBalanced(banks, middle + 1, last);
        return node;
    }

    public PowerBank search(long id) {
        TreeNode current = root;
        while (current != null) {
            if (id == current.data.getId()) return current.data;
            if (id < current.data.getId()) current = current.left;
            else current = current.right;
        }
        return null;
    }

    public boolean update(long id, PowerBank updated) {
        if (updated == null || updated.getId() <= 0 || search(id) == null) return false;
        if (id != updated.getId() && search(updated.getId()) != null) return false;
        if (id == updated.getId()) {
            TreeNode current = root;
            while (current.data.getId() != id)
                current = id < current.data.getId() ? current.left : current.right;
            current.data = updated;
            return true;
        }
        root = deleteNode(root, id);
        return insert(updated);
    }

    public boolean delete(long id) {
        if (search(id) == null) return false;
        root = deleteNode(root, id);
        return true;
    }

    private TreeNode deleteNode(TreeNode node, long id) {
        if (node == null) return null;
        if (id < node.data.getId()) node.left = deleteNode(node.left, id);
        else if (id > node.data.getId()) node.right = deleteNode(node.right, id);
        else {
            if (node.left == null) return node.right;
            if (node.right == null) return node.left;
            TreeNode successor = findMin(node.right);
            node.data = successor.data;
            node.right = deleteNode(node.right, successor.data.getId());
        }
        return node;
    }

    private TreeNode findMin(TreeNode node) {
        while (node.left != null) node = node.left;
        return node;
    }

    public void displayInOrder() {
        if (root == null) {
            System.out.println("No PowerBanks found.");
            return;
        }
        displayInOrder(root);
    }

    /** Returns a snapshot of the inventory ordered by PowerBank ID. */
    public PowerBank[] inOrderTraversal() {
        PowerBank[] result = new PowerBank[count()];
        copyToArray(result, new int[]{0});
        return result;
    }

    /** Finds the lowest-ID available unit at the requested station. */
    public PowerBank findAvailable(long stationId) {
        return findAvailable(root, stationId);
    }

    /** Finds the lowest-ID available unit at any station. */
    public PowerBank findAvailable() {
        return findAvailable(root, null);
    }

    private PowerBank findAvailable(TreeNode node, Long stationId) {
        if (node == null) return null;
        PowerBank left = findAvailable(node.left, stationId);
        if (left != null) return left;
        PowerBank bank = node.data;
        if ("AVAILABLE".equals(bank.getStatus()) && (stationId == null || bank.getStationId() == stationId)) return bank;
        return findAvailable(node.right, stationId);
    }

    private void displayInOrder(TreeNode node) {
        if (node == null) return;
        displayInOrder(node.left);
        System.out.println(node.data);
        displayInOrder(node.right);
    }

    public void copyToArray(PowerBank[] array, int[] index) {
        if (array == null || index == null || index.length == 0) return;
        copyToArray(root, array, index);
    }

    private void copyToArray(TreeNode node, PowerBank[] array, int[] index) {
        if (node == null) return;
        copyToArray(node.left, array, index);
        if (index[0] < array.length) array[index[0]++] = node.data;
        copyToArray(node.right, array, index);
    }

    public int count() {
        return count(root);
    }

    private int count(TreeNode node) {
        if (node == null) return 0;
        return 1 + count(node.left) + count(node.right);
    }
}
