package datastructure.tests;

import datastructure.bst.PowerBankBST;
import datastructure.hashtable.HashTable;
import datastructure.hashtable.LinearProbingHashTable;
import datastructure.heap.Heap;
import datastructure.heap.PriorityHeap;
import datastructure.queue.LinkedQueue;
import datastructure.stack.ArrayStack;
import datastructure.stack.LinkedStack;
import datastructure.linkedlist.*;
import datastructure.models.*;
import datastructure.queue.*;
import datastructure.services.PowerBankService;
import datastructure.sorting.Sorting;

public final class PowerBankDataStructureTests {
    private static int passed, failed;
    // Creates a new PowerBankDataStructureTests.
    private PowerBankDataStructureTests() {}

    // Starts the application.
    public static void main(String[] args) {
        bstInsertSearchDuplicate();
        bstDeleteLeafOneChildTwoChildren();
        bstUpdateAndTraversal();
        reservationFifo();
        reservationRemoveMiddleAndRear();
        reservationEmptyReuse();
        waitingOldestEligible();
        waitingCancelHeadAndTail();
        activeListDeleteHeadMiddleTail();
        activeListRejectDuplicateBank();
        rentalHistoryAppendSearch();
        statusHistoryChronological();
        sortPowerBanks();
        sortStations();
        sortReservations();
        sortRentals();
        mergeSortLargeRentalHistory();
        mergeSortStabilityAndInvalidDates();
        rentalLifecycle();
        automaticWaitingAssignment();
        invalidRentalOperations();
        bstRecursiveAndStatistics();
        bstTraversalsAndRange();
        stackBehaviour();
        queueBehaviour();
        hashTableChainingAndRehash();
        linearProbingTable();
        heapInsertDeleteAndSort();
        priorityHeapTopK();
        sortingAlgorithms();
        System.out.println();
        System.out.println("TEST SUMMARY: " + passed + " passed, " + failed + " failed.");
        if (failed != 0) throw new AssertionError("Regression test failure(s): " + failed);
    }

    // Updates the bst insert search duplicate.
    private static void bstInsertSearchDuplicate() {
        PowerBankBST t = new PowerBankBST();
        check("BST insert/search/duplicate/missing", t.insert(bank(20,1)) && t.insert(bank(10,1))
            && t.insert(bank(30,1)) && !t.insert(bank(20,1)) && t.search(10)!=null
            && t.search(999)==null && t.count()==3);
    }
    // Updates the bst delete leaf one child two children.
    private static void bstDeleteLeafOneChildTwoChildren() {
        PowerBankBST t = new PowerBankBST();
        for(long id:new long[]{50,30,70,20,40,60,80}) t.insert(bank(id,1));
        boolean ok=t.delete(20) && t.delete(30) && t.delete(70);
        PowerBank[] a=t.inOrderTraversal();
        check("BST delete leaf, one-child and two-child nodes",
            ok && ids(a).equals("40,50,60,80"));
    }
    // Updates the bst update and traversal.
    private static void bstUpdateAndTraversal() {
        PowerBankBST t=new PowerBankBST();
        t.insert(bank(30,1)); t.insert(bank(10,1)); t.insert(bank(50,1));
        boolean ok=t.update(10,bank(20,2));
        check("BST update key and in-order traversal",ok && t.search(10)==null
            && t.search(20)!=null && t.search(20).getStationId()==2
            && ids(t.inOrderTraversal()).equals("20,30,50"));
    }
    // Updates the reservation fifo.
    private static void reservationFifo() {
        ReservationQueue q=new ReservationQueue();
        q.enqueue(res(1)); q.enqueue(res(2)); q.enqueue(res(3));
        check("ReservationQueue FIFO",q.dequeue().getId()==1 && q.dequeue().getId()==2
            && q.dequeue().getId()==3 && q.isEmpty());
    }
    // Updates the reservation remove middle and rear.
    private static void reservationRemoveMiddleAndRear() {
        ReservationQueue q=new ReservationQueue();
        q.enqueue(res(1)); q.enqueue(res(2)); q.enqueue(res(3));
        boolean ok=q.removeById(2) && q.removeById(3) && q.enqueue(res(4));
        check("ReservationQueue remove middle/rear and maintain rear",ok
            && q.dequeue().getId()==1 && q.dequeue().getId()==4 && q.isEmpty());
    }
    // Updates the reservation empty reuse.
    private static void reservationEmptyReuse() {
        ReservationQueue q=new ReservationQueue(); q.enqueue(res(7));
        check("ReservationQueue resets and can be reused",q.dequeue().getId()==7
            && q.isEmpty() && q.peek()==null && q.enqueue(res(8)) && q.dequeue().getId()==8);
    }
    // Updates the waiting oldest eligible.
    private static void waitingOldestEligible() {
        GlobalWaitingQueue q=new GlobalWaitingQueue();
        WaitingRequest a=waiter(1,101,1), b=waiter(2,202,2), c=waiter(3,303,1);
        q.enqueue(a); q.enqueue(b); q.enqueue(c);
        WaitingRequest assigned=q.takeNextEligible(bank(900,1));
        WaitingRequest[] rest=q.toArray();
        check("GlobalWaitingQueue selects oldest eligible station request",assigned==a
            && "FULFILLED".equals(a.getStatus()) && a.getAssignedPowerBankId()==900L
            && rest.length==2 && rest[0]==b && rest[1]==c);
    }
    // Updates the waiting cancel head and tail.
    private static void waitingCancelHeadAndTail() {
        GlobalWaitingQueue q=new GlobalWaitingQueue();
        q.enqueue(waiter(1,11,1)); q.enqueue(waiter(2,22,1)); q.enqueue(waiter(3,33,1));
        boolean ok=q.cancelRequest(1) && q.cancelRequest(3) && q.enqueue(waiter(4,44,1));
        WaitingRequest[] a=q.toArray();
        check("GlobalWaitingQueue cancel head/tail and preserve queue links",ok
            && a.length==2 && a[0].getRequestId()==2 && a[1].getRequestId()==4);
    }
    // Updates the active list delete head middle tail.
    private static void activeListDeleteHeadMiddleTail() {
        ActiveRentalList l=new ActiveRentalList();
        l.insert(active(1,101)); l.insert(active(2,102)); l.insert(active(3,103));
        boolean ok=l.delete(1) && l.delete(2) && l.delete(3);
        check("ActiveRentalList delete head/middle/tail and reuse",ok && l.count()==0
            && l.insert(active(4,104)) && l.search(4)!=null && l.count()==1);
    }
    // Updates the active list reject duplicate bank.
    private static void activeListRejectDuplicateBank() {
        ActiveRentalList l=new ActiveRentalList();
        check("ActiveRentalList rejects duplicate active PowerBank",l.insert(active(1,101))
            && !l.insert(active(2,101)) && l.count()==1);
    }
    // Updates the rental history append search.
    private static void rentalHistoryAppendSearch() {
        RentalHistoryList l=new RentalHistoryList();
        RentalRecord a=completed(1,101,"2026-01-01 10:00:00"), b=completed(2,102,"2026-01-02 10:00:00");
        check("RentalHistoryList append/search/duplicate",l.insert(a) && l.insert(b)
            && !l.insert(a) && l.search(2)==b && l.count()==2 && l.toArray().length==2);
    }
    // Updates the status history chronological.
    private static void statusHistoryChronological() {
        StatusHistoryList l=new StatusHistoryList();
        l.insert(new StatusHistory(1,"AVAILABLE","RESERVED","2026-03-02 10:00:00"));
        l.insert(new StatusHistory(1,"RESERVED","RENTED","2026-03-03 10:00:00"));
        l.insert(new StatusHistory(1,null,"AVAILABLE","2026-03-01 10:00:00"));
        StatusHistory[] a=l.searchByPowerBankId(1);
        check("StatusHistoryList chronological insertion/latest search",a.length==3
            && a[0].getChangeDate().startsWith("2026-03-01")
            && a[2].getChangeDate().startsWith("2026-03-03") && l.search(1)==a[2]);
    }
    // Sorts the power banks.
    private static void sortPowerBanks() {
        PowerBank[] a={bank(30,1),bank(10,1),bank(20,1)}; Sorting.sortPowerBanksById(a);
        check("Insertion sort PowerBanks ascending",ids(a).equals("10,20,30"));
    }
    // Sorts the stations.
    private static void sortStations() {
        Station[] a={station(1,2),station(2,7),station(3,4)}; Sorting.sortStationsByAvailability(a);
        check("Insertion sort stations by availability descending",
            a[0].getId()==2 && a[1].getId()==3 && a[2].getId()==1);
    }
    // Sorts the reservations.
    private static void sortReservations() {
        Reservation[] a={new Reservation(1,1,1,"2026-04-03 10:00:00","PENDING"),
            new Reservation(2,1,1,"2026-04-01 10:00:00","PENDING"),
            new Reservation(3,1,1,"2026-04-02 10:00:00","PENDING")};
        Sorting.sortReservationsByDate(a);
        check("Insertion sort reservations oldest first",a[0].getId()==2 && a[1].getId()==3 && a[2].getId()==1);
    }
    // Sorts the rentals.
    private static void sortRentals() {
        RentalRecord[] a={completed(1,101,"2026-05-03 10:00:00"),
            completed(2,102,"2026-05-01 10:00:00"),completed(3,103,"2026-05-02 10:00:00")};
        Sorting.sortRentalsByStartDate(a);
        check("Sort rentals oldest first",a[0].getId()==2 && a[1].getId()==3 && a[2].getId()==1);
    }
    // Merges the sort large rental history.
    private static void mergeSortLargeRentalHistory() {
        RentalRecord[] a=new RentalRecord[12];
        long[] days={9,3,12,1,7,5,11,2,10,4,8,6};
        for(int i=0;i<days.length;i++) a[i]=completed(i+1,101+i,String.format("2026-06-%02d 10:00:00",days[i]));
        Sorting.sortRentalsByDate(a);
        boolean ordered=true;
        for(int i=1;i<a.length;i++)
            if(a[i-1].getStartTime().compareTo(a[i].getStartTime())>0) ordered=false;
        check("Sort orders a 12-record rental history by start date",ordered
            && a[0].getStartTime().startsWith("2026-06-01") && a[11].getStartTime().startsWith("2026-06-12"));
    }
    // Merges the sort stability and invalid dates.
    private static void mergeSortStabilityAndInvalidDates() {
        RentalRecord first=completed(1,101,"2026-07-02 10:00:00");
        RentalRecord second=completed(2,102,"2026-07-02 10:00:00");
        RentalRecord bad=completed(3,103,"not-a-date");
        RentalRecord[] a={bad,first,completed(4,104,"2026-07-01 10:00:00"),second};
        Sorting.sortRentalsByDate(a);
        check("Sort keeps equal dates stable and pushes invalid dates last",a[0].getId()==4
            && a[1]==first && a[2]==second && a[3]==bad);
    }
    // Updates the rental lifecycle.
    private static void rentalLifecycle() {
        PowerBankService s=new PowerBankService(false);
        boolean setup=s.addStation(station(1,0)) && s.addPowerBank(501,1);
        boolean reserved=s.reservePowerBank(77,1), started=s.startRental(77,501);
        boolean returned=s.returnPowerBank(77,501,1);
        boolean pending= "RETURNED_PENDING_REVIEW".equals(s.searchPowerBank(501).getStatus());
        boolean approved=s.reviewReturnedPowerBank(501,true);
        check("Full rental lifecycle reserve/start/return/inspection",setup && reserved && started
            && returned && pending && approved && s.getActiveRentals().count()==0
            && s.getRentalHistory().count()==1 && "AVAILABLE".equals(s.searchPowerBank(501).getStatus())
            && s.getStatusHistory().count()>=4);
    }
    // Updates the automatic waiting assignment.
    private static void automaticWaitingAssignment() {
        PowerBankService s=new PowerBankService(false);
        boolean setup=s.addStation(station(1,0));
        boolean queued=!s.reservePowerBank(88,1) && s.getWaitingRequests().count()==1;
        boolean added=s.addPowerBank(601,1);
        Reservation r=s.getReservations().peek();
        check("Automatic assignment when a PowerBank becomes available",setup && queued && added
            && s.getWaitingRequests().count()==0 && r!=null && r.getCustomerId()==88
            && r.getPowerBankId()==601 && "RESERVED".equals(s.searchPowerBank(601).getStatus()));
    }
    // Updates the invalid rental operations.
    private static void invalidRentalOperations() {
        PowerBankService s=new PowerBankService(false); s.addStation(station(1,0)); s.addPowerBank(701,1);
        boolean ok=!s.reservePowerBank(0,1) && s.reservePowerBank(10,1)
            && !s.startRental(11,701) && !s.returnPowerBank(10,701,999);
        check("Service rejects invalid customer, wrong owner and invalid return station",ok);
    }

    // Updates the bst recursive and statistics.
    private static void bstRecursiveAndStatistics() {
        PowerBankBST t=new PowerBankBST();
        for(long id:new long[]{50,30,70,20,40,60,80}) t.insertRecursive(bank(id,1));
        check("BST recursive insert/search, min, max, height, leaves, sum",
            !t.insertRecursive(bank(50,1)) && t.containsRecursive(60) && !t.containsRecursive(99)
            && t.minimum().getId()==20 && t.maximum().getId()==80
            && t.height()==2 && t.countLeaves()==4 && t.sumOfIds()==350);
    }
    // Updates the bst traversals and range.
    private static void bstTraversalsAndRange() {
        PowerBankBST t=new PowerBankBST();
        for(long id:new long[]{50,30,70,20,40,60,80}) t.insert(bank(id,1));
        StringBuilder bfs=new StringBuilder();
        for(PowerBank b:t.breadthFirst()) bfs.append(b.getId()).append(',');
        StringBuilder pre=new StringBuilder();
        for(PowerBank b:t.preOrder()) pre.append(b.getId()).append(',');
        StringBuilder post=new StringBuilder();
        for(PowerBank b:t.postOrder()) post.append(b.getId()).append(',');
        PowerBank[] range=t.rangeQuery(30,70);
        check("BST breadth-first, pre-order, post-order and range query",
            bfs.toString().equals("50,30,70,20,40,60,80,")
            && pre.toString().equals("50,30,20,40,70,60,80,")
            && post.toString().equals("20,40,30,60,80,70,50,")
            && range.length==5 && range[0].getId()==30 && range[4].getId()==70);
    }
    // Updates the stack behaviour.
    private static void stackBehaviour() {
        ArrayStack<Integer> array=new ArrayStack<>(3);
        array.push(2); array.push(3); array.push(7);
        boolean full=false;
        try { array.push(9); } catch(IllegalStateException expected){ full=true; }
        int firstPop=array.pop(), secondPop=array.pop();
        LinkedStack<String> linked=new LinkedStack<>();
        linked.push("a"); linked.push("b");
        check("ArrayStack LIFO and full guard, LinkedStack LIFO",
            full && firstPop==7 && secondPop==3 && array.size()==1
            && "b".equals(linked.pop()) && "a".equals(linked.peek()) && linked.size()==1);
    }
    // Updates the queue behaviour.
    private static void queueBehaviour() {
        LinkedQueue<Integer> q=new LinkedQueue<>();
        q.enqueue(1); q.enqueue(2); q.enqueue(3);
        int a=q.dequeue(), b=q.dequeue();
        boolean empty=false;
        try { q.dequeue(); q.dequeue(); } catch(java.util.NoSuchElementException expected){ empty=true; }
        check("LinkedQueue FIFO and empty guard", a==1 && b==2 && empty);
    }
    // Updates the hash table chaining and rehash.
    private static void hashTableChainingAndRehash() {
        HashTable<String,Integer> table=new HashTable<>(4,0.75);
        for(int i=0;i<20;i++) table.put("k"+i,i);
        boolean consistent=true;
        for(int i=0;i<20;i++) if(table.get("k"+i)!=i) consistent=false;
        table.remove("k5");
        check("HashTable chaining, rehash past 0.75 and removal",
            consistent && table.size()==19 && table.get("k5")==null
            && table.rehashes()>0 && table.bucketCount()>4);
    }
    // Updates the linear probing table.
    private static void linearProbingTable() {
        LinearProbingHashTable<Integer,String> table=new LinearProbingHashTable<>(8);
        for(int i=0;i<6;i++) table.put(i,"v"+i);
        table.remove(2);
        table.put(9,"v9");
        check("LinearProbingHashTable collision, tombstone and reuse",
            "v1".equals(table.get(1)) && table.get(2)==null && "v9".equals(table.get(9)) && table.size()==6);
    }
    // Updates the heap insert delete and sort.
    private static void heapInsertDeleteAndSort() {
        Heap heap=new Heap();
        for(int v:new int[]{35,20,45,10,30,40,25}) heap.insert(v);
        int max=heap.delete();
        int[] sorted=Heap.heapSort(new int[]{35,20,45,10,30,40,25});
        check("Heap max at root, delete returns maximum, heap sort ascending",
            max==45 && heap.peek()==40 && sorted[0]==10 && sorted[6]==45 && sorted.length==7);
    }
    // Updates the priority heap top k.
    private static void priorityHeapTopK() {
        PriorityHeap<Station> heap=new PriorityHeap<>(
            java.util.Comparator.comparingInt(Station::getAvailablePowerBanks));
        heap.insert(station(1,2)); heap.insert(station(2,7)); heap.insert(station(3,4));
        Object[] top=heap.top(2);
        check("PriorityHeap returns the two best stations", top.length==2
            && ((Station) top[0]).getId()==2 && ((Station) top[1]).getId()==3);
    }
    // Updates the sorting algorithms.
    private static void sortingAlgorithms() {
        int[] base={35,20,45,10,30,40,25};
        int[] selection=base.clone(); Sorting.selectionSort(selection);
        int[] bubble=base.clone(); Sorting.bubbleSort(bubble);
        int[] merge=base.clone(); Sorting.mergeSort(merge);
        int[] quick=base.clone(); Sorting.quickSort(quick);
        int[] heap=base.clone(); Sorting.heapSort(heap);
        int[] insertion=base.clone(); Sorting.insertionSort(insertion);
        String expected="10,20,25,30,35,40,45";
        check("Selection, bubble, merge, quick, heap and insertion sort agree",
            ints(selection).equals(expected) && ints(bubble).equals(expected)
            && ints(merge).equals(expected) && ints(quick).equals(expected)
            && ints(heap).equals(expected) && ints(insertion).equals(expected));
    }

    // Returns the ints.
    private static String ints(int[] values){
        StringBuilder b=new StringBuilder();
        for(int v:values){ if(b.length()>0) b.append(','); b.append(v); }
        return b.toString();
    }

    // Returns the bank.
    private static PowerBank bank(long id,long station){return new PowerBank(id,"AVAILABLE",station);}
    // Returns the res.
    private static Reservation res(long id){return new Reservation(id,100+id,1,500+id,"2026-01-01 10:00:00","PENDING");}
    // Returns the waiter.
    private static WaitingRequest waiter(long id,long customer,long station){return new WaitingRequest(id,customer,station,"2026-01-01 10:00:00","WAITING");}
    // Returns the active.
    private static RentalRecord active(long id,long bank){return new RentalRecord(id,10+id,bank,1,1,"2026-01-01 10:00:00",null,0,0.1);}
    // Returns the completed.
    private static RentalRecord completed(long id,long bank,String start){return new RentalRecord(id,10+id,bank,1,1,start,"2026-01-01 11:00:00",1.0,0.1);}
    // Returns the station.
    private static Station station(long id,int available){return new Station(id,"Station "+id,available,available,true,0.10);}
    // Returns the ids.
    private static String ids(PowerBank[] a){StringBuilder b=new StringBuilder();for(PowerBank p:a){if(b.length()>0)b.append(',');b.append(p.getId());}return b.toString();}
    // Checks by name.
    private static void check(String name,boolean ok){if(ok){passed++;System.out.println("[PASS] "+name);}else{failed++;System.out.println("[FAIL] "+name);}}
}
