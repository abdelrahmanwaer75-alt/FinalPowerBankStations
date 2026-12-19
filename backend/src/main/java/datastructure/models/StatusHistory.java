package datastructure.models;

public class StatusHistory {
    private long eventId;
    private long powerBankId;
    private String oldStatus;
    private String newStatus;
    private String changeDate;

    // Creates a new StatusHistory.
    public StatusHistory(long id, String oldStatus, String newStatus, String date) {
        this(0, id, oldStatus, newStatus, date);
    }

    // Creates a new StatusHistory.
    public StatusHistory(long eventId, long powerBankId, String oldStatus, String newStatus, String date) {
        this.eventId = eventId;
        this.powerBankId = powerBankId;
        this.oldStatus = oldStatus;
        this.newStatus = newStatus;
        this.changeDate = date;
    }

    // Returns the power bank id.
    public long getPowerBankId() { return powerBankId; }
    // Returns the event id.
    public long getEventId() { return eventId; }
    // Returns the old status.
    public String getOldStatus() { return oldStatus; }
    // Returns the new status.
    public String getNewStatus() { return newStatus; }
    // Returns the change date.
    public String getChangeDate() { return changeDate; }

    @Override
    // Returns this object as text.
    public String toString() {
        return "PowerBank " + powerBankId + ": " + oldStatus + " -> " + newStatus + " (" + changeDate + ")";
    }
}
