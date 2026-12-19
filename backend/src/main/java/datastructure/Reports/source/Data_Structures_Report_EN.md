# PowerBank Stations: Data Structures and Algorithms Technical Report

| | |
|---|---|
| **Course** | CSE111 Data Structures (CSE111-CSE210), Alamein International University |
| **Project** | PowerBank Stations, a power-bank rental management system |
| **Deliverable** | Technical report (rubric item 4), written to stand alone next to the code |
| **Team** | Team members and IDs: to be confirmed against the course's final team schedule |

## 1. What the course asked for

The CSE111 project handout asks a team to build one system and to implement the data structures
that system needs **by hand**. The handout is explicit: built-in data-structure or algorithm
implementations must not perform the required operations. The required operations named for the
project family are a **binary search tree for lookup by ID**, a **queue for a waiting list**, a
**linked list for history**, and **sorting for reports**.

The deliverables are a design package, a runnable implementation whose source comments carry every
team member's name and ID, at least five test cases with expected and actual results plus traces,
a technical report, and a demonstration. The rubric scores the algorithm trace (3), the design
package (2), the implementation (4), the technical writing (1) and the discussion (5); a GUI is
worth up to 3 bonus marks and a database up to 2.

This report covers the fourth item and feeds the first, third and fifth: it explains what each
structure is doing in the real system, why that structure and not another one, and what the
evidence is that it behaves correctly.

## 2. The system

PowerBank Stations manages a network of stations that lend power banks to customers and take them
back. The entities are:

| Entity | What it holds |
|---|---|
| `Station` | id, name, total units, available units, active flag, price per minute |
| `PowerBank` | id, station id, status |
| `Reservation` | id, customer id, station id, power bank id, reservation date, status |
| `RentalRecord` | id, customer id, power bank id, start station, return station, start time, end time, cost |
| `WaitingRequest` | request id, customer id, preferred station, request date, status, assigned power bank |
| `StatusHistory` | event id, power bank id, old status, new status, change date |

A power bank moves through a fixed status machine:

```text
AVAILABLE -> RESERVED -> RENTED -> RETURNED_PENDING_REVIEW -> AVAILABLE
     |            |
     +------------+--> UNDER_MAINTENANCE / UNAVAILABLE / RETIRED
```

The data-structure layer (`datastructure/`) is a self-contained Java package with no third-party
dependency. It has four front doors:

1. `Main` - a console menu (the required runnable program).
2. `DataStructureGUI` - a Swing desktop application (the 3-mark GUI bonus).
3. `DatabaseMain` - a JDBC menu that loads a MySQL snapshot into the same structures (the 2-mark
   database bonus).
4. The Spring Boot web application in `backend/` - the same classes are imported by the live
   services, so the structures are not a classroom toy sitting beside the product.

## 3. The package, file by file

| File | Role |
|---|---|
| `bst/PowerBankBST.java`, `bst/TreeNode.java` | Binary search tree of power banks keyed by id |
| `queue/ReservationQueue.java`, `queue/QueueNode.java` | FIFO queue of reservations |
| `queue/GlobalWaitingQueue.java` | One project-wide FIFO waiting list, with station-aware allocation |
| `linkedlist/ActiveRentalList.java`, `linkedlist/ListNode.java` | Linked list of rentals in progress |
| `linkedlist/RentalHistoryList.java` | Linked list of completed rentals |
| `linkedlist/StatusHistoryList.java` | Linked list of status events, kept in date order |
| `sorting/Sorting.java` | Hand-written insertion sort used by every report and list view |
| `models/` | The six entities above, plain Java objects |
| `services/PowerBankService.java` | The rules: inventory, reservation, waiting list, rental lifecycle, reports |
| `Main.java`, `DataStructureGUI.java`, `DatabaseMain.java` | Console, desktop GUI, JDBC front doors |
| `database/schema.sql`, `database/sample_data.sql` | The bonus database |
| `tests/PowerBankDataStructureTests.java` | 21 dependency-free test cases |

## 4. The structures, and why each one is there

### 4.1 Binary search tree - the inventory

**What it does.** `PowerBankBST` holds every power bank in the network, keyed by its id (a `long`).
It supports insert, search, delete, update (including re-keying a node), in-order traversal, a
bulk rebuild from a sorted array, and the domain query the rest of the system actually calls:
`findAvailable(stationId)` - the lowest-id unit that is `AVAILABLE` at a given station.

**Where it is used.**

| Call site | What it does |
|---|---|
| `PowerBankService.addPowerBank` / `deletePowerBank` / `searchPowerBank` | insert, delete and lookup while the operator edits inventory |
| `PowerBankService.reservePowerBank` -> `selectAvailablePowerBank` | picks the exact unit a customer reserves |
| `ReservationService` (web) | builds a BST from the available units at the requested station and asks it for the one to hold |
| `WaitingListService` (web) | walks the tree in order to hand out newly arrived units to waiting customers, lowest id first |
| `DatabaseMain` | loads the whole `powerbanks` table into the tree, then answers menu lookups from it |
| `DataStructureGUI` | the inventory table and the reserve flow |

**Why a BST.**

- Lookup by id is the most frequent operation in the whole system: every reservation, return,
  status change and admin edit starts with "which unit is this?". A balanced tree answers that in
  O(log n) comparisons.
- The tree gives **sorted output for free**. In-order traversal returns units in id order, which is
  exactly the order the admin inventory table, the label printing page and the waiting-list
  allocation need. A hash table would return them in bucket order and we would have to sort again.
- The structure supports ordered navigation the project needs later: the lowest-id available unit at
  a station is found by walking left first, which is a tree walk, not a sort.
- Insert and delete stay cheap as the network grows; the tree grows and shrinks with the inventory
  without copying an array.

**Why not the alternatives.**

| Alternative | Why it was rejected |
|---|---|
| Hash table (O(1) lookup) | Faster for one key, but it destroys order: no sorted traversal, no "lowest id available", no range or neighbouring queries. The reports and the allocation policy both need order. A hash table would also need a hand-written resize and collision strategy, which is more code for less capability here. |
| Array + linear search | O(n) per lookup; with a thousand units and an allocation scan that is thousands of comparisons per request. |
| Sorted array + binary search | O(log n) lookup, but every insert and delete is O(n) because of shifting. Inventory changes on every rental and return. |
| Heap | Gives the minimum, not lookup by id; the system needs both. |
| AVL / red-black tree | Guarantees O(log n) worst case, but the rotations add real complexity and bug surface. Ids arrive in a scattered order in this system, so the tree stays reasonably shaped; where the data *is* sorted, `buildFromSorted` builds a perfectly balanced tree in O(n) instead. |

**Honest weakness.** A plain BST degrades to O(n) if ids arrive already sorted. That is why
`buildFromSorted` exists: the JDBC path loads rows in id order and hands them to that method, which
splits the sorted array at its middle and builds a balanced tree directly, instead of inserting one
by one and degenerating into a linked list.

**Operations and cost.**

| Operation | Average | Worst |
|---|---|---|
| `insert` | O(log n) | O(n) |
| `search` | O(log n) | O(n) |
| `delete` (leaf, one child, two children) | O(log n) | O(n) |
| `update` (same key or re-key) | O(log n) | O(n) |
| `inOrderTraversal`, `copyToArray` | O(n) | O(n) |
| `findAvailable(stationId)` | O(n) scan of the tree | O(n) |
| `buildFromSorted` | O(n) | O(n) |

### 4.2 Queue - reservations and the waiting list

There are two queues, because the system has two different first-come-first-served lines.

**`ReservationQueue`** holds reservations that are already tied to a specific unit and are waiting
for the customer to pick it up. Pure FIFO: enqueue at the rear, dequeue from the front, peek,
search by customer and unit, remove by id, and `toArray` for display. Front and rear are both
maintained, so enqueue and dequeue are O(1), and `removeById` fixes up the rear pointer when the
last node is removed - the classic bug in hand-written queue code, which one of the test cases
targets directly.

**`GlobalWaitingQueue`** holds customers who wanted a unit at a station where none was free. It is
one project-wide queue rather than one queue per station, because the business rule is "who has
waited longest", and a single queue keeps that order visible. Allocation still has to respect the
station the customer chose, so the queue exposes `findNextEligible(bank)` and
`takeNextEligible(bank)`: they walk from the front and take the **oldest request whose preferred
station matches the unit that just became available**, leaving every other request in its original
order. `processNext` is the convenience form that also marks the unit `RESERVED`.

**Where it is used.**

| Call site | What it does |
|---|---|
| `PowerBankService.createReservation` | enqueues the reservation when a unit is held |
| `PowerBankService.startRental` | removes the reservation from the queue when the rental starts |
| `PowerBankService.cancelReservation` | removes a cancelled hold and releases the unit |
| `ReservationService.activeHolds` (web) | builds a `ReservationQueue` from the customer's open holds, so the API returns them in true queue order |
| `WaitingListService.promoteForAvailableStock` (web) | builds the global queue from all waiting customers, then promotes the oldest eligible ones as units arrive |
| `Main`, `DataStructureGUI`, `DatabaseMain` | display and cancel operations |

**Why a queue.**

- A waiting list is a fairness contract, and FIFO is the definition of "first come, first served".
  Enqueue and dequeue are O(1) with a linked node chain, so a thousand waiting customers cost
  nothing to maintain.
- It keeps the arrival order that the business rule depends on, and it does so without a stored
  timestamp sort on every allocation.

**Why not the alternatives.**

| Alternative | Why it was rejected |
|---|---|
| Stack (LIFO) | Serves the newest customer first, which is exactly the unfair behaviour a waiting list must avoid. |
| Priority queue / heap | Right tool when priority is a computed key. Here priority *is* arrival time, so a heap would add O(log n) work and a comparator to reproduce what a queue already gives for free. It would only pay off if a customer could jump the line (gold tier, emergency), which the system does not have. |
| Deque / doubly linked list | Extra pointers and operations nothing calls. We never need to push or pop at both ends. |
| Sorted linked list by timestamp | Allocation becomes O(1) but every enqueue becomes O(n) to find the insertion point. Arrivals are the frequent event. |
| Array-based circular queue | Fixed capacity or a resize path, and the station-aware scan would have to handle wraparound. The node chain is simpler and unbounded. |

**The one place FIFO needed a rule.** With one global queue, a unit that becomes free at station 2
must not be handed to someone waiting for station 5. The queue therefore supports an *eligible*
dequeue: it scans from the front, takes the first request whose preferred station matches, and
unlinks exactly that node, preserving the relative order of everyone else. That is the design
decision this project would be asked about in the discussion, and it is traced in section 7.

### 4.3 Linked lists - the three histories

Three lists, each with a different job.

| List | Contents | Order | Why a list |
|---|---|---|---|
| `ActiveRentalList` | rentals currently in progress | arrival order | Small, churns constantly: a rental is inserted at the tail when it starts and deleted by id when it is returned. Insert and delete without shifting, plus a duplicate guard so one unit cannot be in two active rentals. |
| `RentalHistoryList` | completed rentals | arrival order (chronological by completion) | Append-only and unbounded. It grows for the life of the system, so a linked list never has to reallocate or copy, which is the exact weakness of an array-backed list. |
| `StatusHistoryList` | every status event of every unit | kept in date order on insert | The audit trail. It is inserted already ordered (O(n) insert, O(1) read of the newest event for a unit), because status history is read far more often than it is written - the admin page reads it on every open, and a unit changes status a handful of times a day. |

**Where they are used.**

| Call site | What it does |
|---|---|
| `RentalService.active` (web, `GET /api/rentals/active`) | builds `ActiveRentalList` from the customer's active rentals |
| `RentalService.history` (web, `GET /api/rentals/history`) | splits rows into `ActiveRentalList` and `RentalHistoryList`, merges them and sorts by start date |
| `PowerBankService.startRental` / `returnPowerBank` | moves a rental from active to history on return |
| `PowerBankStatusHistoryService` (web, admin) | rebuilds the audit trail in `StatusHistoryList` and returns it in date order |
| `Main`, `DataStructureGUI`, `DatabaseMain` | display and reporting |

**Why not the alternatives.**

| Alternative | Why it was rejected |
|---|---|
| `ArrayList` / dynamic array | The history is append-heavy and unbounded: an array doubles and copies, which is O(n) amortised work and a large temporary allocation. Deletion from the middle of an active list would shift everything after it. |
| Hash table keyed by rental id | Gives O(1) lookup by id, but loses order, and every screen here is an ordered list. The ordered traversal is the point. |
| BST keyed by id | Would speed up `search(id)`, but the lists are read in full far more often than they are searched by id, and a tree walk allocates or recurses for what a linear pass does in one loop over a small list. |
| Doubly linked list | A back pointer would help delete-by-node; the code deletes by id and walks anyway, so the extra pointer buys nothing. |

**Honest weakness.** Search inside a list is O(n). With the sizes in this system (one customer's
rentals, one unit's status events) that is a handful of nodes, and the web layer already holds the
database rows it needs. The list is doing ordering work, not lookup work.

### 4.4 Sorting - one hand-written algorithm, used everywhere

`Sorting` is a static utility with hand-written insertion sort, no `Arrays.sort`, no `Collections.sort`.

| Method | Key | Order | Used by |
|---|---|---|---|
| `sortPowerBanksById` | power bank id | ascending | console and GUI inventory views |
| `sortStationsByAvailability` | available units | descending | `StationRanking` -> stations page and admin station list |
| `sortReservationsByDate` | reservation date | oldest first, unparsable dates last | reservation report |
| `sortRentalsByDate` / `sortRentalsByStartDate` | start time | oldest first, unparsable dates last | `RentalService.history` - the customer's rental history, then reversed for display |

**Why insertion sort.** It is stable, so equal keys keep the order they arrived in, which matters when
two records share a start date. It sorts in place with no auxiliary array, so the array snapshot handed
in by the service is the only memory used. It is O(n) on data that is already nearly sorted, and the
inventory, station and reservation lists are almost always in that state. It is fifteen lines that can
be traced by hand on a board, which is exactly what the rubric's first item asks for.

**Why not the alternatives.**

| Alternative | Why it was rejected |
|---|---|
| Merge sort | O(n log n) in every case, and the right answer for a list with no known bound. Here every array is a bounded snapshot: one customer's rentals, one network's stations, the units being displayed. On those sizes the asymptotic win does not show, and the algorithm brings an auxiliary array and a recursive split that make the hand trace harder without changing the result. |
| Quick sort | Faster in the average case but unstable, and O(n^2) on already sorted input - which is precisely what the history array looks like when it is loaded in date order from the database. |
| Bubble / selection sort | The same O(n^2) as insertion sort with no best-case win, and bubble sort is strictly worse on nearly sorted input. |
| Heap sort | O(n log n) always, but unstable and needs a heap nothing else in the project uses. |
| `TreeMap` / `Arrays.sort` | Built-in implementations, which the handout forbids for the required operations. |
| Counting / radix sort | Keyed on dates and ids that are not small dense integers; the setup costs more than it saves. |

**Where the cost is bounded.** Every sort runs on an array that is already in memory and is produced by
one report. The largest is a customer's rental history; the web layer builds it per request and the
database returns it in a defined order, so the array is usually nearly sorted and insertion sort lands
near its O(n) case.

## 5. Structures deliberately not used

| Structure | Why the system does not need it |
|---|---|
| Stack | There is no undo, no back-tracking and no nested scope. The nearest candidate, "last action", is answered by the status history list in date order. |
| Hash table | Order is a requirement everywhere here (sorted inventory, FIFO lists, date-ordered history). A hash table would need a companion sort on every read, and a hand-written resize. |
| Heap / priority queue | Priority equals arrival time in this domain, so a queue expresses the rule directly. |
| Graph | Stations are independent; there is no routing between them inside this module. (Route planning lives in the product's separate routing service, outside this package.) |
| AVL / red-black tree | Self-balancing costs rotations and bug surface for a worst case this data rarely reaches; `buildFromSorted` removes the realistic degenerate case. |
| Trie | No prefix search anywhere. |
| Circular buffer | No fixed-size streaming window; nothing overwrites old records here. |

## 6. Where the structures meet the real application

This is the part that separates the project from a classroom exercise: the same classes answer live
HTTP requests in the Spring Boot backend.

| Feature (API) | Service | Structures involved |
|---|---|---|
| Reserve a power bank | `ReservationService.reserve` | `PowerBankBST` (pick the unit), `ReservationQueue` (the hold) |
| My open holds | `ReservationService.activeHolds` | `ReservationQueue` |
| Waiting list join / promote | `WaitingListService` | `GlobalWaitingQueue`, `PowerBankBST` |
| Start a rental | `RentalService.start` | `ActiveRentalList` |
| Active rentals | `RentalService.active` | `ActiveRentalList` |
| Rental history | `RentalService.history` | `ActiveRentalList`, `RentalHistoryList`, insertion sort |
| Stations page / admin station list | `StationService` -> `StationRanking` | insertion sort |
| Admin power-bank audit trail | `PowerBankStatusHistoryService` | `StatusHistoryList` |

## 7. Testing and traces

### 7.1 How the tests run

`tests/PowerBankDataStructureTests.java` is a dependency-free `main` program: no JUnit, no build
tool, nothing to install. `run-tests.ps1` compiles every source file and runs it; each case prints
`[PASS]` or `[FAIL]` and a non-zero exit code signals failure.

### 7.2 Actual results

Compiled with JDK 21 and run on 19 December 2026. Output, verbatim:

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

TEST SUMMARY: 21 passed, 0 failed.
```

### 7.3 Case table

| ID | Area | Input / operation | Expected | Actual |
|---|---|---|---|---|
| BST-01 | insert / search | insert 20, 10, 30; search 10 and 999; insert duplicate 20 | 10 found, 999 absent, duplicate rejected, count 3 | pass |
| BST-02 | delete | from 50,30,70,20,40,60,80 delete leaf 20, one-child 30, two-child 70 | all succeed; in-order 40,50,60,80 | pass |
| BST-03 | update | re-key 10 to 20 | old key gone, new key present with new station | pass |
| Q-01 | FIFO | enqueue 1,2,3; dequeue all | order 1,2,3, then empty | pass |
| Q-02 | unlink | remove middle 2 and rear 3; enqueue 4 | dequeue order 1,4 | pass |
| Q-03 | reuse | enqueue/dequeue, then reuse | front and rear reset, queue usable | pass |
| WQ-01 | eligibility | W1 station 1, W2 station 2, W3 station 1; free a station-1 unit | W1 fulfilled, W2 and W3 keep order | pass |
| WQ-02 | cancel | cancel head and tail, enqueue another | order and rear link correct | pass |
| LL-01 | delete | delete head, middle, tail of an active list | empty, size 0, reusable | pass |
| LL-02 | duplicate | two active rentals for one unit | second rejected | pass |
| LL-03 | history | append two completed rentals, search | both kept, search works, duplicate rejected | pass |
| LL-04 | status order | insert dates out of order | stored chronologically, latest lookup returns newest | pass |
| SORT-01 | insertion | ids 30,10,20 | 10,20,30 | pass |
| SORT-02 | insertion | availability 2,7,4 | 7,4,2 | pass |
| SORT-03 | insertion | Apr 3, Apr 1, Apr 2 | Apr 1, Apr 2, Apr 3 | pass |
| SORT-04 | sort | May 3, May 1, May 2 | May 1, May 2, May 3 | pass |
| SORT-05 | sort, scale | 12 rentals in scrambled date order | strictly ascending by start date | pass |
| SORT-06 | sort, stability | two equal dates, one invalid date | equal dates keep arrival order, invalid date last | pass |
| INT-01 | lifecycle | reserve, start, return, approve | AVAILABLE->RESERVED->RENTED->RETURNED_PENDING_REVIEW->AVAILABLE; active empty; history +1 | pass |
| INT-02 | auto-assign | customer waits, then a unit is added | request fulfilled, reservation created for that customer and unit | pass |
| INT-03 | invalid input | customer 0, wrong renter, bad return station | all rejected, no state change | pass |

### 7.4 Trace A - BST deletion, all three cases

Insert 50, 30, 70, 20, 40, 60, 80.

```text
            50
          /    \
        30      70
       /  \    /  \
     20   40  60   80
```

1. `delete(20)` - leaf. The parent's `left` becomes `null`. Tree: 50(30(–,40),70(60,80)).
2. `delete(30)` - one child (40). The parent links straight to the child: `50.left = 40`.
3. `delete(70)` - two children. Find the minimum of the right subtree (80). Copy 80 into the 70
   node, then delete the original 80 leaf. Result: 50(40,80(60,–)).
4. `inOrderTraversal()` walks left, node, right and returns **40, 50, 60, 80** - the value the test
   asserts.

### 7.5 Trace B - reservation queue, front and rear pointers

| Step | Queue (front -> rear) | rear pointer |
|---|---|---|
| start | empty | null |
| enqueue R1 | R1 | R1 |
| enqueue R2 | R1 -> R2 | R2 |
| enqueue R3 | R1 -> R2 -> R3 | R3 |
| removeById(R2) | R1 -> R3 | R3 |
| removeById(R3) | R1 | **R1** (rear repaired, not left dangling) |
| enqueue R4 | R1 -> R4 | R4 |
| dequeue | R4 | R4 |
| dequeue | empty | null |

Dequeue order: **R1, R4**. Without the rear repair at step 6, the next enqueue would write through a
freed node and silently lose R4; that is the failure this case exists to catch.

### 7.6 Trace C - waiting queue with a station rule

Queue: W1(customer 1, station 1), W2(customer 2, station 2), W3(customer 3, station 1).
A unit at **station 1** becomes available.

1. Scan from the front: W1 is waiting and prefers station 1 - eligible.
2. Unlink W1 only. `front` becomes W2; the queue is now W2 -> W3, order untouched.
3. `W1.assign(unit)` sets the unit id and status `FULFILLED`.
4. W2 and W3 stay queued, in that order, for their own stations.

Result: the oldest eligible customer is served, a customer waiting for another station is not
skipped ahead of, and no one loses their place.

### 7.7 Trace D - linked-list deletion at the three positions

Start: `head -> L1 -> L2 -> L3 <- tail`, size 3.

1. `delete(L1)`: head moves to L2.
2. `delete(L2)`: head moves to L3; L3 is still the tail.
3. `delete(L3)`: head and tail both become `null`, size 0.
4. `insert(L4)`: head = tail = L4, size 1.

The tail pointer is repaired at each step, which is what makes step 4 correct.

### 7.8 Trace E - insertion sort on a 12-record history

Input start dates: 09, 03, 12, 01, 07, 05, 11, 02, 10, 04, 08, 06. The algorithm keeps a sorted prefix
and inserts each new element into it, shifting larger elements one place right.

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

The shift stops at the first element that is not strictly greater, so the sort is stable: two records
with the same start date keep the order they arrived in, and a record with an unparsable date stays at
the end. That is what case SORT-06 checks.

### 7.9 Trace F - the rental lifecycle end to end

1. `addStation(1)`, `addPowerBank(501, 1)`: 501 is `AVAILABLE`, station 1 shows 1 of 1 available.
2. `reservePowerBank(77, 1)`: `findAvailable(1)` returns 501; a `Reservation` is enqueued; 501 becomes
   `RESERVED`; station availability drops to 0.
3. `startRental(77, 501)`: an `ActiveRentalList` node is created, the reservation leaves the queue,
   501 becomes `RENTED`.
4. `returnPowerBank(77, 501, 1)`: the record is completed with cost, removed from the active list,
   appended to `RentalHistoryList`, 501 becomes `RETURNED_PENDING_REVIEW`.
5. `reviewReturnedPowerBank(501, true)`: 501 returns to `AVAILABLE`, availability rises to 1, and the
   waiting-list hook runs.

Every transition is checked against the status machine before it happens; an illegal one throws
instead of silently corrupting the inventory counters.

## 8. Complexity summary

| Structure | Operation | Cost |
|---|---|---|
| BST | insert / search / delete / update | O(log n) average, O(n) worst |
| BST | in-order traversal | O(n) |
| BST | `buildFromSorted` | O(n) |
| Queue | enqueue / dequeue / peek | O(1) |
| Queue | search / remove by id | O(n) |
| Waiting queue | eligible dequeue | O(n) scan |
| Linked list | insert at tail / delete by id (after walk) | O(1) / O(n) |
| Status list | ordered insert | O(n) |
| Status list | latest event for a unit | O(n) |
| Insertion sort | best / average / worst | O(n) / O(n^2) / O(n^2) |

## 9. Limitations, stated plainly

1. **The web layer rebuilds the structures per request.** The database is the source of truth, so
   each call constructs a tree or list from rows. That keeps the structures honest and stateless, but
   it means the tree's asymptotic advantage is smaller in the web path than in the console, where
   the structure lives for the whole session. A production system would keep a cache and invalidate
   it; that was out of scope.
2. **A plain BST can degenerate.** Mitigated by `buildFromSorted` on bulk loads, not eliminated. A
   self-balancing tree is the textbook fix and was deliberately not written (see 4.1).
3. **`findAvailable` is O(n), not O(log n).** It must skip unavailable nodes, so it walks in order.
   A per-station availability index would make it faster at the cost of a second structure to keep
   in sync.
4. **List search is linear.** Fine at this size, wrong at a million rows.
5. **The GUI uses Swing collections** (`ArrayList`, `HashMap`) for table models and rendering
   plumbing. Those are not required operations: every lookup, queue, history and sort that the
   rubric asks about goes through the hand-written classes.
6. **The status history list keeps every event in one ordered list.** Reads of one unit's history
   are O(n) in the total number of events, not in that unit's events. A per-unit index would fix it.

## 10. How to run

```powershell
# console program
powershell -ExecutionPolicy Bypass -File .\run-console.ps1

# desktop GUI (bonus)
powershell -ExecutionPolicy Bypass -File .\run-gui.ps1

# test suite
powershell -ExecutionPolicy Bypass -File .\run-tests.ps1
```

The database bonus needs MySQL 8; load `database/schema.sql` then `database/sample_data.sql`, set the
connection details at the top of `DatabaseMain`, and run it.

## 11. Submission

- GitHub repository: https://github.com/abdelrahmanwaer75-alt/FinalPowerBankStations
- Working website: https://www.powerpanks.store
- UI prototype:

## 12. References

1. Alamein International University, Faculty of Computer Science & Engineering. *CSE111 Data
   Structures - Project Descriptions, Guidelines, Required Deliverables and Project Rubric.*
   Course handout, pp. 1–6.
2. Oracle. *Java SE 21 API Specification.* https://docs.oracle.com/en/java/javase/21/
3. Oracle. *Java Tutorials - Collections Framework.*
   https://docs.oracle.com/javase/tutorial/collections/ (read to know which built-in structures
   were deliberately not used for the required operations)
4. Oracle. *JDBC Basics.* https://docs.oracle.com/javase/tutorial/jdbc/basics/
5. Oracle. *Java SE 21 API - Swing.*
   https://docs.oracle.com/en/java/javase/21/docs/api/java.desktop/javax/swing/package-summary.html
6. Oracle. *MySQL Connector/J Developer Guide.* https://dev.mysql.com/doc/connector-j/en/
7. Cormen, Leiserson, Rivest, Stein. *Introduction to Algorithms*, 4th ed. - BST, queue, list and
   insertion sort complexity bounds.
