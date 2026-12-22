package datastructure.bst;

import datastructure.models.PowerBank;
import datastructure.queue.LinkedQueue;
import datastructure.stack.LinkedStack;

public class PowerBankBST {
    private TreeNode root;

    // Adds a power bank.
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

    // Rebuilds the tree from a PowerBank array already sorted by ID in O(n).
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

    // Builds a balanced tree from the given range of a sorted array.
    private TreeNode buildBalanced(PowerBank[] banks, int first, int last) {
        if (first > last) return null;
        int middle = first + (last - first) / 2;
        TreeNode node = new TreeNode(banks[middle]);
        node.left = buildBalanced(banks, first, middle - 1);
        node.right = buildBalanced(banks, middle + 1, last);
        return node;
    }

    // Finds the power bank with this id.
    public PowerBank search(long id) {
        TreeNode current = root;
        while (current != null) {
            if (id == current.data.getId()) return current.data;
            if (id < current.data.getId()) current = current.left;
            else current = current.right;
        }
        return null;
    }

    // Replaces the stored power bank that has this id.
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

    // Removes the power bank with this id.
    public boolean delete(long id) {
        if (search(id) == null) return false;
        root = deleteNode(root, id);
        return true;
    }

    // Deletes the node.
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

    // Returns the node with the smallest id.
    private TreeNode findMin(TreeNode node) {
        while (node.left != null) node = node.left;
        return node;
    }

    // Displays the values in order.
    public void displayInOrder() {
        if (root == null) {
            System.out.println("No PowerBanks found.");
            return;
        }
        displayInOrder(root);
    }

    // Returns a snapshot of the inventory ordered by PowerBank ID.
    public PowerBank[] inOrderTraversal() {
        PowerBank[] result = new PowerBank[count()];
        // Copies the values to array.
        copyToArray(result, new int[]{0});
        return result;
    }

    // Finds the lowest-ID available unit at the requested station.
    public PowerBank findAvailable(long stationId) {
        return findAvailable(root, stationId);
    }

    // Finds the lowest-ID available unit at any station.
    public PowerBank findAvailable() {
        return findAvailable(root, null);
    }

    // Finds the available power banks at one station.
    // An explicit stack walks the tree in order, so a deep tree cannot overflow the call
    // stack, and the lowest id is still the first one found.
    private PowerBank findAvailable(TreeNode node, Long stationId) {
        if (node == null) return null;
        java.util.ArrayDeque<TreeNode> pending = new java.util.ArrayDeque<>();
        TreeNode current = node;
        while (current != null || !pending.isEmpty()) {
            while (current != null) {
                pending.push(current);
                current = current.left;
            }
            TreeNode next = pending.pop();
            PowerBank bank = next.data;
            if ("AVAILABLE".equals(bank.getStatus())
                    && (stationId == null || bank.getStationId() == stationId)) {
                return bank;
            }
            current = next.right;
        }
        return null;
    }

    // Displays the values in order.
    private void displayInOrder(TreeNode node) {
        if (node == null) return;
        displayInOrder(node.left);
        System.out.println(node.data);
        displayInOrder(node.right);
    }

    // Copies the values to array.
    public void copyToArray(PowerBank[] array, int[] index) {
        if (array == null || index == null || index.length == 0) return;
        copyToArray(root, array, index);
    }

    // Copies the values to array.
    private void copyToArray(TreeNode node, PowerBank[] array, int[] index) {
        if (node == null) return;
        copyToArray(node.left, array, index);
        if (index[0] < array.length) array[index[0]++] = node.data;
        copyToArray(node.right, array, index);
    }

    // Returns how many records are stored. Iterative on purpose: a deep tree built from
    // sorted ids would overflow the call stack, and the count is asked for on every print.
    public int count() {
        if (root == null) return 0;
        int total = 0;
        java.util.ArrayDeque<TreeNode> pending = new java.util.ArrayDeque<>();
        pending.push(root);
        while (!pending.isEmpty()) {
            TreeNode node = pending.pop();
            total++;
            if (node.left != null) pending.push(node.left);
            if (node.right != null) pending.push(node.right);
        }
        return total;
    }

    // Recursive insert.
    public boolean insertRecursive(PowerBank bank) {
        if (bank == null || bank.getId() <= 0) return false;
        if (search(bank.getId()) != null) return false;
        root = insertRecursive(root, bank);
        return true;
    }

    // Adds the recursive.
    private TreeNode insertRecursive(TreeNode node, PowerBank bank) {
        if (node == null) return new TreeNode(bank);
        if (bank.getId() < node.data.getId()) node.left = insertRecursive(node.left, bank);
        else if (bank.getId() > node.data.getId()) node.right = insertRecursive(node.right, bank);
        return node;
    }

    // Recursive search.
    public boolean containsRecursive(long id) { return searchRecursive(root, id) != null; }

    // Searches for the recursive.
    private PowerBank searchRecursive(TreeNode node, long id) {
        if (node == null) return null;
        if (id == node.data.getId()) return node.data;
        return id < node.data.getId() ? searchRecursive(node.left, id) : searchRecursive(node.right, id);
    }

    // Smallest id in the tree, or null when the tree is empty.
    public PowerBank minimum() {
        if (root == null) return null;
        TreeNode node = root;
        while (node.left != null) node = node.left;
        return node.data;
    }

    // Largest id in the tree, or null when the tree is empty.
    public PowerBank maximum() {
        if (root == null) return null;
        TreeNode node = root;
        while (node.right != null) node = node.right;
        return node.data;
    }

    // Number of edges on the longest path from the root to a leaf; an empty tree has height -1.
    public int height() { return height(root); }

    // Returns the height.
    private int height(TreeNode node) {
        if (node == null) return -1;
        int left = height(node.left);
        int right = height(node.right);
        return 1 + Math.max(left, right);
    }

    // Nodes with no children at all.
    public int countLeaves() { return countLeaves(root); }

    // Counts the leaves.
    private int countLeaves(TreeNode node) {
        if (node == null) return 0;
        if (node.left == null && node.right == null) return 1;
        return countLeaves(node.left) + countLeaves(node.right);
    }

    // Sum of every id in the tree.
    public long sumOfIds() { return sumOfIds(root); }

    // Returns the sum of ids.
    private long sumOfIds(TreeNode node) {
        if (node == null) return 0;
        return node.data.getId() + sumOfIds(node.left) + sumOfIds(node.right);
    }

    // Breadth-first traversal: level by level, driven by a queue.
    public PowerBank[] breadthFirst() {
        PowerBank[] result = new PowerBank[count()];
        if (root == null) return result;
        LinkedQueue<TreeNode> queue = new LinkedQueue<>();
        queue.enqueue(root);
        int index = 0;
        while (!queue.isEmpty()) {
            TreeNode node = queue.dequeue();
            result[index++] = node.data;
            if (node.left != null) queue.enqueue(node.left);
            if (node.right != null) queue.enqueue(node.right);
        }
        return result;
    }

    // Depth-first pre-order, iterative, using a stack: node, left subtree, right subtree.
    public PowerBank[] preOrder() {
        PowerBank[] result = new PowerBank[count()];
        if (root == null) return result;
        LinkedStack<TreeNode> stack = new LinkedStack<>();
        stack.push(root);
        int index = 0;
        while (!stack.isEmpty()) {
            TreeNode node = stack.pop();
            result[index++] = node.data;
            if (node.right != null) stack.push(node.right);
            if (node.left != null) stack.push(node.left);
        }
        return result;
    }

    // Depth-first post-order: left subtree, right subtree, node.
    public PowerBank[] postOrder() {
        PowerBank[] result = new PowerBank[count()];
        // Updates the post order.
        postOrder(root, result, new int[]{0});
        return result;
    }

    // Updates the post order.
    private void postOrder(TreeNode node, PowerBank[] result, int[] index) {
        if (node == null) return;
        postOrder(node.left, result, index);
        postOrder(node.right, result, index);
        if (index[0] < result.length) result[index[0]++] = node.data;
    }

    // Every unit whose id falls between two bounds, in id order, without visiting the rest.
    public PowerBank[] rangeQuery(long lowId, long highId) {
        PowerBank[] buffer = new PowerBank[count()];
        int found = collectRange(root, lowId, highId, buffer, 0);
        PowerBank[] result = new PowerBank[found];
        System.arraycopy(buffer, 0, result, 0, found);
        return result;
    }

    // Returns the collect range.
    private int collectRange(TreeNode node, long low, long high, PowerBank[] buffer, int index) {
        if (node == null) return index;
        if (node.data.getId() > low) index = collectRange(node.left, low, high, buffer, index);
        if (node.data.getId() >= low && node.data.getId() <= high) buffer[index++] = node.data;
        if (node.data.getId() < high) index = collectRange(node.right, low, high, buffer, index);
        return index;
    }
}
