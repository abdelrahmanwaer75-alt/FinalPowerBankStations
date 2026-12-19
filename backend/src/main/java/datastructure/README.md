# PowerBank Stations – PowerBank Rental Management System

## Project Overview

**PowerBank Stations** is a Java-based PowerBank Rental Management System developed as a Data Structures course project.

The system provides a simple way to manage PowerBank stations, inventory, reservations, rentals, returns, and waiting lists.

It demonstrates the practical implementation of fundamental Data Structures and Algorithms using Java, including:

- Binary Search Tree (BST), including recursive insert/search, BFS, DFS and statistics
- Queue (reservation queue, global waiting queue, linked FIFO queue)
- Stack (array-based and linked)
- Hash Table (separate chaining and linear probing, with rehashing)
- Heap (array-based max-heap and a comparator-driven priority heap)
- Linked List (active rentals, rental history, status history)
- Sorting: insertion, selection, bubble, merge, quick and heap sort

The main goal is to organize the rental process efficiently while applying Data Structures concepts to a real-world problem.

---

## Team Members

| No. | Student Name | Student ID |
|---|---|---|
| 1 | Elsayed, Abdelrahman Mohamed Ahmed | 24100576 |
| 2 | Warda, Abdelrahman Ali Aboumangod Mohamed | 24100575 |
| 3 | Ibrahim, Mohamed Abdulrahman Abdulmawla | 24100625 |
| 4 | Elbyaa, Mohamed Hamed Ahmed | 24101840 |
| 5 | Hassan, Youssef Said Elsayad | 24102126 |
| 6 | Nafea, Moemen Shazly Gomaa Ahmed | 24100649 |

---

## Main Features

### 1. Station Management
- Manage multiple PowerBank stations.
- Store station information.
- Organize PowerBanks according to their stations.
- Check PowerBank availability.

### 2. PowerBank Inventory Management
- Add new PowerBanks.
- Search for PowerBanks.
- Update PowerBank information.
- Track PowerBank status.
- Organize inventory using a Binary Search Tree.

### 3. Reservation Management
- Create customer reservations.
- Maintain reservations in FIFO order.
- Process reservations according to availability.
- Support waiting requests when no PowerBank is available.

### 4. Waiting Queue Management
- Maintain a global waiting queue.
- Process eligible requests based on station availability.
- Assign available PowerBanks to waiting customers.
- Preserve the order of requests that cannot currently be served.

### 5. Rental Management
- Start a rental operation.
- Track active rentals.
- Update rental status.
- Store completed rental records.

### 6. Return Management
- Process PowerBank returns.
- Update PowerBank availability.
- Record return information.
- Maintain rental history.

### 7. Sorting
- Sort PowerBanks.
- Sort stations.
- Sort reservations.
- Sort rental records.

---

## Data Structures and Algorithms

The project uses manually implemented Data Structures to demonstrate how they work internally.

### 1. Binary Search Tree (BST)

The Binary Search Tree is used to organize and search PowerBank inventory.

**Main Operations:**
- Insert a PowerBank.
- Search for a PowerBank.
- Delete a PowerBank.
- Traverse the tree.

**Average Time Complexity:**

| Operation | Average Complexity |
|---|---|
| Insertion | O(log n) |
| Searching | O(log n) |
| Deletion | O(log n) |
| Traversal | O(n) |

*Note: In the worst case, an unbalanced BST may require O(n) time.*

### 2. Queue

The Queue follows the FIFO (First In, First Out) principle.

It is used to manage reservations and waiting requests.

**Main Operations:**
- Enqueue: Add a new request.
- Dequeue: Remove the first request.
- Peek: View the next request.
- Check whether the queue is empty.

**Time Complexity:**

| Operation | Complexity |
|---|---|
| Enqueue | O(1) |
| Dequeue | O(1) |
| Peek | O(1) |

### 3. Linked List

Linked Lists are used to maintain rental records and history.

They provide dynamic storage for records.

**Main Operations:**
- Add a new record.
- Remove a record.
- Search for a record.
- Traverse the list.

**Time Complexity:**

| Operation | Complexity |
|---|---|
| Insert at Head | O(1) |
| Search | O(n) |
| Traversal | O(n) |

### 4. Insertion Sort

Insertion Sort is used to organize project records.

It is applied to sorting operations such as PowerBanks, stations, reservations, and rentals. It is
stable, in place, and O(n) on data that is already nearly sorted, which is the shape of most of the
arrays this project sorts; its quadratic worst case is bounded here because the lists are bounded and
small.

**Time Complexity:**

| Case | Complexity |
|---|---|
| Best Case | O(n) |
| Average Case | O(n²) |
| Worst Case | O(n²) |

---


### 5. Stack (Lab 4)

`ArrayStack` and `LinkedStack` are the two forms the lab builds: an array with a `top` index that
starts at -1, and a linked list whose first node is the top. push, pop, peek and isEmpty are O(1).

### 6. Hash Table (Lecture 06)

`HashTable` resolves collisions by separate chaining: each bucket is a linked list, the load factor
is entries / buckets, and past 0.75 the table doubles its bucket array and reinserts every entry.
`LinearProbingHashTable` is the open-addressing form: it probes the next slot, wraps around, and
marks removed slots with tombstones so a search does not stop early. Both are O(1) average for put,
get and remove, and neither keeps order.

### 7. Heap (Lecture 07, Lab 08)

`Heap` is the array-based max-heap: the array is the tree, `parent(i) = (i-1)/2`, insert bubbles up,
delete takes the root and sinks the last element, `buildHeap` is O(n), and `heapSort` sorts in place.
`PriorityHeap` is the same structure driven by a comparator, so the project can ask for "the stations
with the fewest free units" or "the ticket that has waited longest" without a second implementation.

## System Workflow

The system follows a structured rental lifecycle:

```text
Customer
   |
   v
Create Reservation
   |
   v
Check PowerBank Availability
   |
   +----------------------+
   |                      |
Available              Not Available
   |                      |
   v                      v
Assign PowerBank       Add to Waiting Queue
   |                      |
   v                      v
Start Rental           Wait for Availability
   |                      |
   v                      v
Active Rental          Assign When Available
   |
   v
Return PowerBank
   |
   v
Update PowerBank Status
   |
   v
Complete Rental
   |
   v
Save Rental History
---

## Where the structures are used in the application

The same classes answer live HTTP requests in the Spring Boot backend, not only the console and GUI:

| Feature | Service | Structures |
|---|---|---|
| Reserve a power bank | `ReservationService.reserve` | `PowerBankBST`, `ReservationQueue` |
| My open holds | `ReservationService.activeHolds` | `ReservationQueue` |
| Waiting list join and promotion | `WaitingListService` | `GlobalWaitingQueue`, `PowerBankBST` |
| Start a rental | `RentalService.start` | `ActiveRentalList` |
| Active rentals | `RentalService.active` | `ActiveRentalList` |
| Rental history | `RentalService.history` | `ActiveRentalList`, `RentalHistoryList`, insertion sort |
| Stations page and admin station list | `StationService` -> `StationRanking` | insertion sort |
| Admin power-bank audit trail | `PowerBankStatusHistoryService` | `StatusHistoryList` |
| Admin return inspection queue | `ReturnReviewService.queue` | `LinkedQueue` (FIFO), `HashTable` (images per return) |
| Stations page and admin station list | `StationService`, `AdminStationService` | `HashTable` (stock per station) |
| Admin dashboard "stations needing attention" | `AdminController.overview` | `PriorityHeap` |
| Customer rental history (newest first) | `RentalService.history` | `ArrayStack` (LIFO), merge sort |

## Testing

```powershell
powershell -ExecutionPolicy Bypass -File .\run-tests.ps1
```

The suite is `tests/PowerBankDataStructureTests.java`: 30 dependency-free cases covering the BST,
both queues, the three linked lists, every sorting algorithm, the hash tables, the heap, the stacks and queues, and the full rental lifecycle. It needs
only a JDK 17+; there is no JUnit and no build tool. The expected results, the actual output and the
traces are in `TESTING_AND_TRACES.md`.

## Running

```powershell
powershell -ExecutionPolicy Bypass -File .\run-console.ps1   # console program
powershell -ExecutionPolicy Bypass -File .\run-gui.ps1       # desktop GUI (bonus)
powershell -ExecutionPolicy Bypass -File .\run-tests.ps1     # test suite
```
