package datastructure.services;

/** Behaviour of {@link PowerBankService}, so collaborators depend on the contract and not the class. */
public interface IPowerBankService {

    datastructure.bst.PowerBankBST getPowerBanks();
    datastructure.queue.ReservationQueue getReservations();
    datastructure.queue.GlobalWaitingQueue getWaitingRequests();
    datastructure.linkedlist.RentalHistoryList getRentalHistory();
    datastructure.linkedlist.ActiveRentalList getActiveRentals();
    datastructure.linkedlist.StatusHistoryList getStatusHistory();
    boolean addStation(datastructure.models.Station p0);
    boolean addStationWithInitialPowerBanks(datastructure.models.Station p0, int p1);
    datastructure.models.Station findStation(long p0);
    boolean updateStation(long p0, java.lang.String p1, double p2);
    boolean deactivateStation(long p0);
    void displayStations();
    datastructure.models.Station[] getStationsSortedByAvailability();
    boolean addPowerBank(long p0, long p1);
    boolean addPowerBank(long p0, long p1, java.lang.String p2);
    int addPowerBanks(long p0, int p1, java.lang.String p2);
    datastructure.models.PowerBank searchPowerBank(long p0);
    boolean deletePowerBank(long p0);
    boolean updatePowerBankStatus(long p0, java.lang.String p1);
    boolean reviewReturnedPowerBank(long p0, boolean p1);
    boolean reservePowerBank(long p0, long p1);
    long createWaitingRequest(long p0, long p1);
    boolean cancelWaitingRequest(long p0);
    boolean startRental(long p0, long p1);
    boolean returnPowerBank(long p0, long p1, long p2);
    boolean cancelReservation(long p0);
    boolean cancelNextReservation();
    void displayInventory();
    void displayWaitingQueue();
    void displayActiveRentals();
    void displayRentalHistory();
    void displayStatusHistory();
    void displayReservations();
    datastructure.models.PowerBank[] getPowerBanksSortedById();
    datastructure.models.PowerBank[] getPowerBanksByStatus(java.lang.String p0);
    datastructure.models.Reservation[] getReservationsSortedByDate();
    datastructure.models.RentalRecord[] getRentalsSortedByDate();
    void displayReports();
}
