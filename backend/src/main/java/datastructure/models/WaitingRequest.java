package datastructure.models;

public class WaitingRequest {
    private final long requestId;
    private final long customerId;
    private final long preferredStationId;
    private final String requestDate;
    private String status;
    private Long assignedPowerBankId;

    // Creates a new WaitingRequest.
    public WaitingRequest(long requestId, long customerId, long preferredStationId,
                          String requestDate, String status) {
        this.requestId = requestId;
        this.customerId = customerId;
        this.preferredStationId = preferredStationId;
        this.requestDate = requestDate;
        this.status = status == null ? "WAITING" : status;
    }

    // Returns the request id.
    public long getRequestId() { return requestId; }
    // Returns the customer id.
    public long getCustomerId() { return customerId; }
    // Returns the preferred station id.
    public long getPreferredStationId() { return preferredStationId; }
    // Returns the request date.
    public String getRequestDate() { return requestDate; }
    // Returns the status.
    public String getStatus() { return status; }
    // Returns the assigned power bank id.
    public Long getAssignedPowerBankId() { return assignedPowerBankId; }
    // Sets the status.
    public void setStatus(String status) { this.status = status; }
    // Updates the assign.
    public void assign(long powerBankId) { this.assignedPowerBankId = powerBankId; this.status = "FULFILLED"; }
    // Updates the requeue.
    public void requeue() { this.assignedPowerBankId = null; this.status = "WAITING"; }

    @Override public String toString() {
        return "WaitingRequest{id=" + requestId + ", customer=" + customerId
                + ", preferredStation=" + preferredStationId + ", requestedAt=" + requestDate
                + ", status=" + status + (assignedPowerBankId == null ? "" : ", powerBank=" + assignedPowerBankId) + "}";
    }
}
