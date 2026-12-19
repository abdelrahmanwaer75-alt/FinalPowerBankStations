package datastructure.models;

public class Reservation {
    private long id;
    private long customerId;
    private long stationId;
    private long powerBankId;
    private String reservationDate;
    private String status;

    // Creates a new Reservation.
    public Reservation(long id, long customerId, long stationId, String date, String status) {
        this(id, customerId, stationId, -1, date, status);
    }

    // Creates a new Reservation.
    public Reservation(long id, long customerId, long stationId, long powerBankId, String date, String status) {
        this.id = id;
        this.customerId = customerId;
        this.stationId = stationId;
        this.powerBankId = powerBankId;
        this.reservationDate = date;
        this.status = status;
    }

    // Returns the id.
    public long getId() { return id; }
    // Returns the customer id.
    public long getCustomerId() { return customerId; }
    // Returns the station id.
    public long getStationId() { return stationId; }
    // Returns the power bank id.
    public long getPowerBankId() { return powerBankId; }
    // Returns the reservation date.
    public String getReservationDate() { return reservationDate; }
    // Returns the status.
    public String getStatus() { return status; }
    // Sets the status.
    public void setStatus(String status) { this.status = status; }

    @Override
    // Returns this object as text.
    public String toString() {
        return "Reservation{id=" + id + ", customer=" + customerId + ", station=" + stationId
                + ", powerBank=" + powerBankId + ", date=" + reservationDate + ", status=" + status + "}";
    }
}
