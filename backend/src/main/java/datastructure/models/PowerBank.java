package datastructure.models;

public class PowerBank {
    private long id;
    private long stationId;
    private String status;

    // Creates a new PowerBank.
    public PowerBank(long id, String status, long stationId) {
        this.id = id;
        this.status = status;
        this.stationId = stationId;
    }

    // Returns the id.
    public long getId() { return id; }
    // Returns the station id.
    public long getStationId() { return stationId; }
    // Returns the status.
    public String getStatus() { return status; }
    // Sets the id.
    public void setId(long id) { this.id = id; }
    // Sets the station id.
    public void setStationId(long stationId) { this.stationId = stationId; }
    // Sets the status.
    public void setStatus(String status) { this.status = status; }

    @Override
    // Returns this object as text.
    public String toString() {
        return "PowerBank{id=" + id + ", status=" + status + ", stationId=" + stationId + "}";
    }
}
