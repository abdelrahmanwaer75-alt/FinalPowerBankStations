# Test Evidence and Representative Traces

## Execution
Run from the repository root:
```powershell
powershell -ExecutionPolicy Bypass -File .\run-tests.ps1
```
The script compiles all Java source files and runs `datastructure.tests.PowerBankDataStructureTests`. A test is counted as passed only when its assertion is true. A failing assertion prints `[FAIL]` and returns a non-zero process exit code.

## Test cases and expected results

| ID | Area | Input / operation | Expected result |
|---|---|---|---|
| BST-01 | BST insert/search | Insert 20, 10, 30; search 10 and 999; insert duplicate 20 | Search 10 succeeds, 999 absent, duplicate rejected, count 3 |
| BST-02 | BST delete | Delete leaf 20, one-child node 30, two-child node 70 from tree 50,30,70,20,40,60,80 | All succeed; in-order result 40,50,60,80 |
| BST-03 | BST update | Update key 10 to 20 | Old key absent; new key present; traversal 20,30,50 |
| Q-01 | Reservation FIFO | Enqueue 1,2,3; dequeue all | Dequeue order 1,2,3 |
| Q-02 | Queue links | Remove middle 2 and rear 3; enqueue 4 | Queue valid; dequeue order 1,4 |
| Q-03 | Queue empty/reuse | Enqueue/dequeue, then reuse | Front/rear reset and queue works again |
| WQ-01 | Waiting FIFO eligibility | W1 station 1, W2 station 2, W3 station 1; allocate station-1 bank | W1 fulfilled; W2,W3 remain in order |
| WQ-02 | Waiting cancellation | Cancel head and tail, enqueue another | Remaining order and rear link correct |
| LL-01 | Active list deletion | Delete head, middle, tail | Empty list has size 0 and can be reused |
| LL-02 | Duplicate active bank | Insert two rentals for same PowerBank | Second insertion rejected |
| LL-03 | Rental history | Append two completed rentals and search | Both retained; search succeeds; duplicate rejected |
| LL-04 | Status history | Insert timestamps out of order | Chronological order; latest lookup returns newest |
| SORT-01 | PowerBank sort | IDs 30,10,20 | 10,20,30 ascending |
| SORT-02 | Station sort | Availability 2,7,4 | 7,4,2 descending |
| SORT-03 | Reservation sort | Dates Apr 3, Apr 1, Apr 2 | Apr 1, Apr 2, Apr 3 |
| SORT-04 | Rental sort | Dates May 3, May 1, May 2 | May 1, May 2, May 3 |
| SORT-05 | Sort, scale | 12 rentals in scrambled date order | Strictly ascending by start date |
| SORT-06 | Sort, stability | Two equal dates and one invalid date | Equal dates keep arrival order, invalid date last |
| INT-01 | Rental lifecycle | Add station/bank; reserve; start; return; approve | AVAILABLE → RESERVED → RENTED → RETURNED_PENDING_REVIEW → AVAILABLE; active list empty; history +1 |
| INT-02 | Automatic assignment | Customer waits at empty station; add available bank | Waiting request fulfilled and reservation assigned to that customer and bank |
| INT-03 | Invalid operations | Invalid customer, wrong renter, nonexistent return station | Operations rejected |
| BST-04 | Recursive forms and statistics | Recursive insert and search, minimum, maximum, height, leaf count, sum of ids | Duplicate rejected, min 20, max 80, height 2, 4 leaves, sum 350 |
| BST-05 | Traversals and range | Breadth-first, pre-order, post-order, range query 30..70 on the same tree | BFS 50,30,70,20,40,60,80; range returns 5 ids in order |
| ST-01 | Stacks | Push past capacity on an array stack, pop a linked stack | Full stack refused, LIFO order 7 then 3 |
| LQ-01 | Linked queue | Enqueue 1,2,3, dequeue all, then dequeue an empty queue | FIFO 1,2, then the empty case is refused |
| HT-01 | Hash table, chaining | Insert 20 keys into 4 buckets, remove one | Every key found, size 19, at least one rehash, bucket count grew |
| HT-02 | Hash table, linear probing | Insert 6 keys, remove one, insert another | Tombstone skipped, removed key absent, new key found |
| HP-01 | Heap | Insert 7 values, delete the root, heap sort the same values | Root 45, next 40, sorted 10..45 |
| HP-02 | Priority heap | Three stations, take the best two | Station 2 then station 3 |
| SORT-07 | All six sorts | Same 7 values through selection, bubble, merge, quick, heap, insertion | All six produce 10,20,25,30,35,40,45 |

## Actual results

Compiled with JDK 21 (javac 21.0.13.1) and run on 19 December 2026 with
`java datastructure.tests.PowerBankDataStructureTests`. Output, verbatim:

```text
[PASS] BST insert/search/duplicate/missing
[PASS] BST delete leaf, one-child and two-child nodes
[PASS] BST update key and in-order traversal
[PASS] ReservationQueue FIFO
[PASS] ReservationQueue remove middle/rear and maintain rear
[PASS] ReservationQueue resets and can be reused
[PASS] GlobalWaitingQueue selects oldest eligible station request
[PASS] GlobalWaitingQueue cancel head/tail and preserve queue links
[PASS] ActiveRentalList delete head/middle/tail and reuse
[PASS] ActiveRentalList rejects duplicate active PowerBank
[PASS] RentalHistoryList append/search/duplicate
[PASS] StatusHistoryList chronological insertion/latest search
[PASS] Insertion sort PowerBanks ascending
[PASS] Insertion sort stations by availability descending
[PASS] Insertion sort reservations oldest first
[PASS] Sort rentals oldest first
[PASS] Sort orders a 12-record rental history by start date
[PASS] Sort keeps equal dates stable and pushes invalid dates last
[PASS] Full rental lifecycle reserve/start/return/inspection
[PASS] Automatic assignment when a PowerBank becomes available
[PASS] Service rejects invalid customer, wrong owner and invalid return station
[PASS] BST recursive insert/search, min, max, height, leaves, sum
[PASS] BST breadth-first, pre-order, post-order and range query
[PASS] ArrayStack LIFO and full guard, LinkedStack LIFO
[PASS] LinkedQueue FIFO and empty guard
[PASS] HashTable chaining, rehash past 0.75 and removal
[PASS] LinearProbingHashTable collision, tombstone and reuse
[PASS] Heap max at root, delete returns maximum, heap sort ascending
[PASS] PriorityHeap returns the two best stations
[PASS] Selection, bubble, merge, quick, heap and insertion sort agree

TEST SUMMARY: 30 passed, 0 failed.
```

## Representative traces

### Trace A — BST deletion (leaf, one child, two children)
Insert in order: 50, 30, 70, 20, 40, 60, 80.

Initial tree:
```text
          50
        /    \
      30      70
     /  \    /  \
   20   40  60  80
```
1. Delete 20 (leaf): remove it; `30.left = null`.
2. Delete 30 (one child): link its parent directly to node 40.
3. Delete 70 (two children): the implementation finds the minimum node in the right subtree, which is 80. Copy 80 into the 70 node and delete the original 80 leaf.
Final in-order sequence: **40, 50, 60, 80**.

### Trace B — ReservationQueue front/rear
Operations: enqueue R1, R2, R3 → remove R2 → remove R3 → enqueue R4 → dequeue twice.

| Step | Front → Rear |
|---|---|
| Start | empty |
| Enqueue R1 | R1 |
| Enqueue R2 | R1 → R2 |
| Enqueue R3 | R1 → R2 → R3 |
| Remove R2 | R1 → R3 |
| Remove R3 | R1 (rear must point to R1) |
| Enqueue R4 | R1 → R4 |
| Dequeue | R4 |
| Dequeue | empty; front = null and rear = null |

Expected dequeue order: **R1, R4**.

### Trace C — ActiveRentalList delete links
Initial: `head → L1 → L2 → L3 ← tail`.
1. Delete L1: head moves to L2.
2. Delete L2: head moves to L3; L3 remains tail.
3. Delete L3: head and tail become null; size becomes 0.
4. Insert L4: head and tail both point to L4.
Final: **head = tail = L4, size = 1**.

### Trace D — GlobalWaitingQueue station eligibility
Queue: W1(customer 101, station 1) → W2(customer 202, station 2) → W3(customer 303, station 1). Available bank B900 belongs to station 1.
- Scan from front: W1 is the first request whose preferred station matches bank B900.
- Remove W1, mark it FULFILLED and assign PowerBank ID 900.
- W2 and W3 retain their relative order.
Expected queue: **W2 → W3**; W1 has `assignedPowerBankId = 900`.

### Trace E — Complete rental lifecycle
Initial: active station S1; B501 is AVAILABLE.

| Operation | Bank status | Reservation queue | Active rentals | Completed history |
|---|---|---|---:|---:|
| Initial | AVAILABLE | empty | 0 | 0 |
| Customer 77 reserves | RESERVED | R(customer 77, B501) | 0 | 0 |
| Customer 77 starts rental | RENTED | empty | 1 | 0 |
| Customer 77 returns B501 | RETURNED_PENDING_REVIEW | empty | 0 | 1 |
| Inspection approves | AVAILABLE | empty | 0 | 1 |

The return duration and charge depend on execution time, so the automated test verifies successful completion and non-negative cost rather than asserting a fixed amount.

### Trace F — Automatic waiting assignment
1. Create active station S1 with zero inventory.
2. Customer 88 requests a reservation; no unit exists, so W1 enters the waiting queue.
3. Add B601 to S1 with AVAILABLE status.
4. The service selects the oldest eligible waiter.
5. W1 becomes FULFILLED and is assigned B601; B601 becomes RESERVED and a reservation for customer 88 is added.
Expected: waiting queue empty; reservation belongs to customer 88 and B601; B601 status RESERVED.

## Scope and limitations
These are deterministic tests of in-memory structures and service workflows. They do not establish MySQL concurrency correctness, GUI behavior, load capacity, security or complete live-database integration.

### Trace E - Insertion sort on a 12-record rental history

Input start dates: 09, 03, 12, 01, 07, 05, 11, 02, 10, 04, 08, 06.

The algorithm keeps a sorted prefix and inserts each new element into it, shifting larger elements one
place to the right.

| Step | Key inserted | Sorted prefix after the insertion |
|---|---|---|
| 1 | 09 | 09 |
| 2 | 03 | 03, 09 |
| 3 | 12 | 03, 09, 12 |
| 4 | 01 | 01, 03, 09, 12 |
| 5 | 07 | 01, 03, 07, 09, 12 |
| 6 | 05 | 01, 03, 05, 07, 09, 12 |
| 7 | 11 | 01, 03, 05, 07, 09, 11, 12 |
| 8 | 02 | 01, 02, 03, 05, 07, 09, 11, 12 |
| 9 | 10 | 01, 02, 03, 05, 07, 09, 10, 11, 12 |
| 10 | 04 | 01, 02, 03, 04, 05, 07, 09, 10, 11, 12 |
| 11 | 08 | 01, 02, 03, 04, 05, 07, 08, 09, 10, 11, 12 |
| 12 | 06 | 01, 02, 03, 04, 05, 06, 07, 08, 09, 10, 11, 12 |

The comparisons are stable (a key stops shifting at the first element that is not strictly greater), so
two records with the same start date keep the order they arrived in, and a record whose date cannot be
parsed stays at the end.

### Trace F - Full rental lifecycle

1. `addStation(1)`, `addPowerBank(501,1)`: 501 is AVAILABLE, station shows 1 of 1 available.
2. `reservePowerBank(77,1)`: `findAvailable(1)` returns 501, a reservation is enqueued, 501 becomes
   RESERVED, availability 0.
3. `startRental(77,501)`: an ActiveRentalList node is created, the reservation leaves the queue, 501
   becomes RENTED.
4. `returnPowerBank(77,501,1)`: the record completes with cost, leaves the active list, is appended to
   RentalHistoryList, 501 becomes RETURNED_PENDING_REVIEW.
5. `reviewReturnedPowerBank(501,true)`: 501 returns to AVAILABLE, availability 1, and the waiting-list
   hook runs.

Every transition is validated against the status machine before it is applied.
