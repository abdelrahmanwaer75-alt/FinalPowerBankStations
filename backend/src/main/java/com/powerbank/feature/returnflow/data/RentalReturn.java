package com.powerbank.feature.returnflow.data;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import com.powerbank.feature.station.data.Station;
import com.powerbank.feature.rental.data.Rental;

@Entity
@Table(name = "returns")
public class RentalReturn {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 20)
    private String reference;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "rental_id", nullable = false, unique = true)
    private Rental rental;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "return_station_id")
    private Station returnStation;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ReturnStatus status = ReturnStatus.PENDING_REVIEW;

    @Column(name = "returned_at")
    private Instant returnedAt;

    @Column(name = "final_duration_minutes")
    private Integer finalDurationMinutes;

    @Column(name = "final_cost", precision = 10, scale = 2)
    private BigDecimal finalCost;

    /** Money the return earns back, held until a person approves the photos. */
    @Column(name = "held_refund", precision = 10, scale = 2)
    private BigDecimal heldRefund;

    /** Money the return still owes for time used, taken when the return is decided. */
    @Column(name = "held_charge", precision = 10, scale = 2)
    private BigDecimal heldCharge;

    /** What a rejected return took from the customer, as the person who rejected it set it. */
    @Column(name = "rejection_amount", precision = 10, scale = 2)
    private BigDecimal rejectionAmount;

    /** Why the return was rejected, in the words the customer is shown. */
    @Column(name = "rejection_reason", columnDefinition = "TEXT")
    private String rejectionReason;

    protected RentalReturn() {}

    public RentalReturn(String reference, Rental rental, Station returnStation, Instant returnedAt,
                        int minutes, BigDecimal cost) {
        this.reference = reference;
        this.rental = rental;
        this.returnStation = returnStation;
        this.returnedAt = returnedAt;
        this.finalDurationMinutes = minutes;
        this.finalCost = cost;
    }

    public void setStatus(ReturnStatus status) { this.status = status; }

    public void hold(BigDecimal refund, BigDecimal charge) {
        this.heldRefund = refund;
        this.heldCharge = charge;
    }

    public void reject(BigDecimal amount, String reason) {
        this.rejectionAmount = amount;
        this.rejectionReason = reason;
    }

    public BigDecimal getRejectionAmount() { return rejectionAmount; }
    public String getRejectionReason() { return rejectionReason; }
    public BigDecimal getHeldRefund() { return heldRefund; }
    public BigDecimal getHeldCharge() { return heldCharge; }

    public Long getId() { return id; }
    public String getReference() { return reference; }
    public Rental getRental() { return rental; }
    public Station getReturnStation() { return returnStation; }
    public ReturnStatus getStatus() { return status; }
    public Instant getReturnedAt() { return returnedAt; }
    public Integer getFinalDurationMinutes() { return finalDurationMinutes; }
    public BigDecimal getFinalCost() { return finalCost; }
}
