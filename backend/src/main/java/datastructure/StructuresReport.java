package datastructure;

import datastructure.bst.PowerBankBST;
import datastructure.hashtable.HashTable;
import datastructure.heap.Heap;
import datastructure.heap.PriorityHeap;
import datastructure.linkedlist.StatusHistoryList;
import datastructure.models.PowerBank;
import datastructure.models.Station;
import datastructure.models.StatusHistory;
import datastructure.models.WaitingRequest;
import datastructure.queue.GlobalWaitingQueue;
import datastructure.queue.LinkedQueue;
import datastructure.sorting.Sorting;
import datastructure.stack.ArrayStack;

import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;

/**
 * The live view of the structures that are not otherwise on screen: the BST statistics, the hash
 * table that indexes devices by id, the max-heap of stations, the stack of recent status events,
 * the FIFO queue of waiting customers, and a timing comparison of the six sorting algorithms.
 *
 * Shared by the desktop GUI, the console menu and the preview harness, so all three show the same
 * numbers.
 */
public final class StructuresReport {
    private StructuresReport() {}

    public static String build(PowerBankBST inventory, List<Station> stations,
                               StatusHistoryList statusHistory, GlobalWaitingQueue waiting) {
        StringBuilder text = new StringBuilder();

        PowerBank[] byId = inventory.inOrderTraversal();
        text.append("BINARY SEARCH TREE  (Lecture 05, Labs 5-6)").append('\n');
        text.append("  nodes: ").append(inventory.count())
                .append("   height: ").append(inventory.height())
                .append("   leaves: ").append(inventory.countLeaves()).append('\n');
        if (inventory.count() > 2 && inventory.height() == inventory.count() - 1) {
            text.append("  note: ids arrived in sorted order, so the tree is a chain. A plain BST degrades to a")
                    .append("\n        list on sorted input; buildFromSorted() rebuilds it balanced.").append('\n');
        }
        if (byId.length > 0) {
            text.append("  minimum id: ").append(inventory.minimum().getId())
                    .append("   maximum id: ").append(inventory.maximum().getId())
                    .append("   sum of ids: ").append(inventory.sumOfIds()).append('\n');
            text.append("  breadth-first (queue): ");
            PowerBank[] level = inventory.breadthFirst();
            for (int i = 0; i < Math.min(12, level.length); i++) text.append(level[i].getId()).append(' ');
            if (level.length > 12) text.append("...");
            text.append('\n');
        }

        HashTable<Long, String> index = new HashTable<>();
        for (PowerBank bank : byId) index.put(bank.getId(), bank.getStatus());
        text.append("\nHASH TABLE, separate chaining  (Lecture 06)").append('\n');
        text.append("  entries: ").append(index.size())
                .append("   buckets: ").append(index.bucketCount())
                .append("   load factor: ").append(String.format("%.2f", index.loadFactor()))
                .append("   collisions: ").append(index.collisions())
                .append("   rehashes: ").append(index.rehashes())
                .append("   longest chain: ").append(index.longestChain()).append('\n');
        text.append("  lookup by id is O(1) average; the table keeps no order, so the tree still owns the ordered views.").append('\n');

        PriorityHeap<Station> mostAvailable = new PriorityHeap<>(
                Comparator.comparingInt(Station::getAvailablePowerBanks));
        for (Station station : stations) mostAvailable.insert(station);
        text.append("\nMAX-HEAP, array based  (Lecture 07, Lab 8)").append('\n');
        Object[] best = mostAvailable.top(Math.min(3, stations.size()));
        for (Object item : best) {
            Station station = (Station) item;
            text.append("  ").append(station.getName())
                    .append(": ").append(station.getAvailablePowerBanks()).append(" available of ")
                    .append(station.getTotalPowerBanks()).append('\n');
        }
        int[] sample = new int[Math.min(15, stations.size())];
        for (int i = 0; i < sample.length; i++) sample[i] = stations.get(i).getAvailablePowerBanks();
        Heap heap = Heap.buildHeap(sample.clone());
        text.append("  heap array (level order): ");
        for (int value : heap.toArray()) text.append(value).append(' ');
        text.append('\n');

        ArrayStack<StatusHistory> recent = new ArrayStack<>(Math.max(1, statusHistory.count()));
        for (StatusHistory event : statusHistory.toArray()) recent.push(event);
        text.append("\nSTACK, LIFO  (Lab 4)").append('\n');
        int shown = 0;
        while (!recent.isEmpty() && shown < 5) {
            text.append("  ").append(recent.pop()).append('\n');
            shown++;
        }

        LinkedQueue<WaitingRequest> fifo = new LinkedQueue<>();
        for (WaitingRequest request : waiting.toArray()) fifo.enqueue(request);
        text.append("\nQUEUE, FIFO  (Lab 4)").append('\n');
        int served = 0;
        while (!fifo.isEmpty() && served < 5) {
            text.append("  ").append(fifo.dequeue()).append('\n');
            served++;
        }
        if (served == 0) text.append("  nobody is waiting").append('\n');

        int size = 2000;
        int[] base = new int[size];
        Random random = new Random(20261219L);
        for (int i = 0; i < size; i++) base[i] = random.nextInt(100_000);
        text.append("\nSORTING COMPARISON on ").append(size).append(" random integers (milliseconds)").append('\n');
        text.append("  ").append(sortTiming("insertion", base, Sorting::insertionSort)).append('\n');
        text.append("  ").append(sortTiming("selection", base, Sorting::selectionSort)).append('\n');
        text.append("  ").append(sortTiming("bubble", base, Sorting::bubbleSort)).append('\n');
        text.append("  ").append(sortTiming("merge", base, Sorting::mergeSort)).append('\n');
        text.append("  ").append(sortTiming("quick", base, Sorting::quickSort)).append('\n');
        text.append("  ").append(sortTiming("heap", base, Sorting::heapSort)).append('\n');

        return text.toString();
    }

    private static String sortTiming(String name, int[] source, Consumer<int[]> algorithm) {
        int[] copy = source.clone();
        long start = System.nanoTime();
        algorithm.accept(copy);
        long elapsed = System.nanoTime() - start;
        boolean ordered = true;
        for (int i = 1; i < copy.length; i++) if (copy[i - 1] > copy[i]) { ordered = false; break; }
        return String.format("%-10s %7.2f ms   %s", name, elapsed / 1_000_000.0, ordered ? "sorted" : "WRONG ORDER");
    }
}
