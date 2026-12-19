package datastructure;

import java.util.Scanner;
import datastructure.models.PowerBank;
import datastructure.models.Reservation;
import datastructure.models.RentalRecord;
import datastructure.models.Station;
import datastructure.services.PowerBankService;
import datastructure.utils.InputHelper;

public class Main {
    // Starts the application.
    public static void main(String[] args) {
        Scanner scanner = new Scanner(System.in);
        InputHelper input = new InputHelper(scanner);
        PowerBankService service = new PowerBankService();
        int choice;

        do {
            System.out.println("\n========== POWERBANK STATIONS ==========");
            System.out.println("1. PowerBank Management");
            System.out.println("2. Reservation Management");
            System.out.println("3. Rental Management");
            System.out.println("4. Station Management");
            System.out.println("5. History (rental and status)");
            System.out.println("6. Sorting");
            System.out.println("7. Reports");
            System.out.println("8. Structures view (hash table, heap, stack, sorting)");
            System.out.println("0. Exit");
            choice = input.readInt("Choose: ");

            switch (choice) {
                case 1: powerBankMenu(input, service); break;
                case 2: reservationMenu(input, service); break;
                case 3: rentalMenu(input, service); break;
                case 4: stationMenu(input, service); break;
                case 5: historyMenu(input, service); break;
                case 6: sortingMenu(input, service); break;
                case 7: service.displayReports(); break;
                case 8: System.out.println(StructuresReport.build(service.getPowerBanks(),
                        java.util.Arrays.asList(service.getStationsSortedByAvailability()),
                        service.getStatusHistory(), service.getWaitingRequests())); break;
                case 0: System.out.println("Goodbye!"); break;
                default: System.out.println("Invalid choice.");
            }
        } while (choice != 0);
        scanner.close();
    }

    // Updates the power bank menu.
    private static void powerBankMenu(InputHelper in, PowerBankService service) {
        int choice;
        do {
            System.out.println("\n--- POWERBANKS ---");
            System.out.println("1. Display all (BST InOrder)");
            System.out.println("2. Search by ID");
            System.out.println("3. Add PowerBank(s)");
            System.out.println("4. Change status (Available / Maintenance)");
            System.out.println("5. Delete PowerBank");
            System.out.println("0. Back");
            choice = in.readInt("Choose: ");
            switch (choice) {
                case 1: service.displayInventory(); break;
                case 2: {
                    PowerBank bank = service.searchPowerBank(in.readLong("PowerBank ID: "));
                    System.out.println(bank == null ? "Not found." : bank);
                    break;
                }
                case 3: {
                    service.displayStations();
                    long station = in.readLong("Station ID: ");
                    int quantity = in.readInt("Number of PowerBanks to add: ");
                    String status = in.readLine("Initial status (AVAILABLE/UNDER_MAINTENANCE/UNAVAILABLE): ");
                    int added = service.addPowerBanks(station, quantity, status);
                    if (added == quantity && quantity > 0) {
                        System.out.println(added + " PowerBank(s) added with generated IDs.");
                        if ("AVAILABLE".equalsIgnoreCase(status.trim()))
                            System.out.println("Any eligible waiting customers were served automatically; check the inventory for current statuses.");
                    } else System.out.println("Could not add the requested quantity. Check the station, status, and quantity.");
                    break;
                }
                case 4: {
                    long id = in.readLong("PowerBank ID: ");
                    String status = in.readLine("New status (AVAILABLE/UNDER_MAINTENANCE/UNAVAILABLE/RETIRED): ");
                    System.out.println(service.updatePowerBankStatus(id, status) ? "Updated." : "Could not update.");
                    break;
                }
                case 5: {
                    long id = in.readLong("PowerBank ID: ");
                    System.out.println(service.deletePowerBank(id) ? "Deleted from the inventory; status history is retained." : "Could not delete: not found or currently reserved, rented, or awaiting inspection.");
                    break;
                }
                case 0: break;
                default: System.out.println("Invalid choice.");
            }
        } while (choice != 0);
    }

    // Updates the reservation menu.
    private static void reservationMenu(InputHelper in, PowerBankService service) {
        int choice;
        do {
            System.out.println("\n--- RESERVATIONS (FIFO QUEUE) ---");
            System.out.println("1. Make reservation");
            System.out.println("2. Display queue");
            System.out.println("3. Cancel reservation by ID");
            System.out.println("4. Cancel next reservation");
            System.out.println("5. Display global waiting queue");
            System.out.println("6. Cancel waiting request by ID");
            System.out.println("0. Back");
            choice = in.readInt("Choose: ");
            switch (choice) {
                case 1: {
                    long customer = in.readLong("Customer ID: ");
                    long station = in.readLong("Station ID: ");
                    if (service.getWaitingRequests().searchByCustomerAndStation(customer, station) != null) {
                        System.out.println("This customer already has an active waiting request for that station.");
                        break;
                    }
                    boolean reserved = service.reservePowerBank(customer, station);
                    if (reserved) System.out.println("Reservation created.");
                    else {
                        var request = service.getWaitingRequests().searchByCustomerAndStation(customer, station);
                        if (request != null)
                            System.out.println("No device was immediately available. Waiting request " + request.getRequestId() + " was added.");
                        else System.out.println("Could not reserve: check that the customer ID is positive and the station exists and is active.");
                    }
                    break;
                }
                case 2: service.displayReservations(); break;
                case 3: {
                    long id = in.readLong("Reservation ID: ");
                    System.out.println(service.cancelReservation(id) ? "Cancelled." : "Reservation not found.");
                    break;
                }
                case 4: System.out.println(service.cancelNextReservation() ? "Next reservation cancelled." : "Queue is empty."); break;
                case 5: service.displayWaitingQueue(); break;
                case 6: {
                    long requestId = in.readLong("Waiting request ID: ");
                    System.out.println(service.cancelWaitingRequest(requestId)
                            ? "Waiting request " + requestId + " cancelled."
                            : "No active waiting request was found with ID " + requestId + ".");
                    break;
                }
                case 0: break;
                default: System.out.println("Invalid choice.");
            }
        } while (choice != 0);
    }

    // Updates the rental menu.
    private static void rentalMenu(InputHelper in, PowerBankService service) {
        int choice;
        do {
            System.out.println("\n--- RENTALS ---");
            System.out.println("1. Start rental");
            System.out.println("2. Return PowerBank");
            System.out.println("3. Display active rentals");
            System.out.println("4. Display rental history");
            System.out.println("5. Review returned PowerBank");
            System.out.println("0. Back");
            choice = in.readInt("Choose: ");
            switch (choice) {
                case 1: {
                    long customer = in.readLong("Customer ID: ");
                    long bank = in.readLong("PowerBank ID: ");
                    System.out.println(service.startRental(customer, bank) ? "Rental started." : "Could not start rental.");
                    break;
                }
                case 2: {
                    long customer = in.readLong("Customer ID: ");
                    long bank = in.readLong("PowerBank ID: ");
                    long station = in.readLong("Return station ID: ");
                    System.out.println(service.returnPowerBank(customer, bank, station) ? "Returned successfully." : "Return failed.");
                    break;
                }
                case 3: service.displayActiveRentals(); break;
                case 4: service.displayRentalHistory(); break;
                case 5: {
                    PowerBank[] pending = service.getPowerBanksByStatus("RETURNED_PENDING_REVIEW");
                    if (pending.length == 0) {
                        System.out.println("No returned PowerBanks are waiting for inspection.");
                        break;
                    }
                    System.out.println("Returned PowerBanks awaiting inspection:");
                    for (PowerBank bank : pending) System.out.println(bank);
                    long bankId = in.readLong("PowerBank ID to review: ");
                    String decision = in.readLine("Inspection result (APPROVE/REJECT): ").trim();
                    if ("APPROVE".equalsIgnoreCase(decision)) {
                        System.out.println(service.reviewReturnedPowerBank(bankId, true)
                                ? "Inspection approved. The PowerBank is available or reserved for the oldest eligible waiter."
                                : "Could not approve: this PowerBank is not awaiting inspection or its station inventory is inconsistent.");
                    } else if ("REJECT".equalsIgnoreCase(decision)) {
                        System.out.println(service.reviewReturnedPowerBank(bankId, false)
                                ? "Inspection rejected. The PowerBank is unavailable until repaired."
                                : "Could not reject: this PowerBank is not awaiting inspection.");
                    } else System.out.println("Invalid decision. Enter APPROVE or REJECT.");
                    break;
                }
                case 0: break;
                default: System.out.println("Invalid choice.");
            }
        } while (choice != 0);
    }

    // Updates the station menu.
    private static void stationMenu(InputHelper in, PowerBankService service) {
        int choice;
        do {
            System.out.println("\n--- STATIONS ---");
            System.out.println("1. Display stations");
            System.out.println("2. Add station");
            System.out.println("3. Update station name and price");
            System.out.println("4. Deactivate station");
            System.out.println("5. Sort by available PowerBanks");
            System.out.println("0. Back");
            choice = in.readInt("Choose: ");
            switch (choice) {
                case 1: service.displayStations(); break;
                case 2: {
                    long id = in.readLong("Station ID: ");
                    String name = in.readLine("Station name: ");
                    double price = in.readDouble("Price per minute (EGP): ");
                    int initialAvailable = in.readInt("Initial available PowerBanks: ");
                    System.out.println(service.addStationWithInitialPowerBanks(
                            new Station(id, name, 0, 0, true, price), initialAvailable)
                            ? "Station and its initial available PowerBanks added."
                            : "Could not add the station. Check its ID, name, price, and initial quantity.");
                    break;
                }
                case 3: {
                    long id = in.readLong("Station ID: ");
                    String name = in.readLine("New name: ");
                    double price = in.readDouble("New price per minute (EGP): ");
                    System.out.println(service.updateStation(id, name, price) ? "Updated." : "Could not update.");
                    break;
                }
                case 4: {
                    long id = in.readLong("Station ID: ");
                    System.out.println(service.deactivateStation(id) ? "Deactivated." : "Station not found.");
                    break;
                }
                case 5:
                    for (Station station : service.getStationsSortedByAvailability()) System.out.println(station);
                    break;
                case 0: break;
                default: System.out.println("Invalid choice.");
            }
        } while (choice != 0);
    }

    // Updates the history menu.
    private static void historyMenu(InputHelper in, PowerBankService service) {
        int choice;
        do {
            System.out.println("\n--- HISTORY ---");
            System.out.println("1. Rental history");
            System.out.println("2. Status change history");
            System.out.println("0. Back");
            choice = in.readInt("Choose: ");
            if (choice == 1) service.displayRentalHistory();
            else if (choice == 2) service.displayStatusHistory();
            else if (choice != 0) System.out.println("Invalid choice.");
        } while (choice != 0);
    }

    // Updates the sorting menu.
    private static void sortingMenu(InputHelper input, PowerBankService service) {
        int choice;
        System.out.println("\n--- SORTING (INSERTION SORT) ---");
        System.out.println("1. PowerBanks by ID");
        System.out.println("2. Stations by availability");
        System.out.println("3. Reservations by date");
        System.out.println("4. Rental records by start date");
        choice = input.readInt("Choose: ");
        switch (choice) {
            case 1:
                for (PowerBank bank : service.getPowerBanksSortedById()) System.out.println(bank);
                break;
            case 2:
                for (Station station : service.getStationsSortedByAvailability()) System.out.println(station);
                break;
            case 3:
                for (Reservation reservation : service.getReservationsSortedByDate()) System.out.println(reservation);
                break;
            case 4:
                for (RentalRecord rental : service.getRentalsSortedByDate()) System.out.println(rental);
                break;
            default: System.out.println("Invalid choice.");
        }
    }
}
