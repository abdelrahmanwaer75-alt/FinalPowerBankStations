package com.powerbank.feature.rental.data;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import com.powerbank.feature.station.data.Station;
import com.powerbank.feature.station.data.PowerBank;
import com.powerbank.feature.reservation.data.Reservation;
import com.powerbank.feature.pricing.data.PricingPlan;
import com.powerbank.feature.customer.data.UserAccount;

@Entity
@Table(name = "rentals")
public class Rental {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 20)
    private String reference;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private UserAccount user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "powerbank_id", nullable = false)
    private PowerBank powerBank;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pickup_station_id", nullable = false)
    private Station pickupStation;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reservation_id", unique = true)
    private Reservation reservation;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pricing_plan_id")
    private PricingPlan pricingPlan;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RentalStatus status = RentalStatus.ACTIVE;

    @Column(name = "start_time", nullable = false)
    private Instant startTime;

    @Column(name = "end_time")
    private Instant endTime;

    @Column(name = "duration_minutes")
    private Integer durationMinutes;

    @Column(name = "estimated_cost", precision = 10, scale = 2)
    private BigDecimal estimatedCost;

    @Column(name = "final_cost", precision = 10, scale = 2)
    private BigDecimal finalCost;

    /** Charged once when the rental starts, from the plan the rental is priced on. */
    @Column(name = "reservation_fee", precision = 10, scale = 2)
    private BigDecimal reservationFee;

    /** Charged once when the device comes back after the booked time. */
    @Column(name = "late_fee", precision = 10, scale = 2)
    private BigDecimal lateFee;

    /** The hours the customer bought at pickup, in minutes. */
    @Column(name = "planned_minutes")
    private Integer plannedMinutes;

    /** What those hours cost, taken from the wallet when the rental started. */
    @Column(name = "prepaid_amount", precision = 10, scale = 2)
    private BigDecimal prepaidAmount;

    /** A late fee the wallet could not cover; the customer owes it before renting again. */
    @Column(name = "outstanding_amount", precision = 10, scale = 2)
    private BigDecimal outstandingAmount;

    /** When the "time is nearly up" notice was sent, so it is sent once. */
    @Column(name = "balance_warned_at")
    private Instant balanceWarnedAt;

    protected Rental() {}

    public Rental(String reference, UserAccount user, PowerBank powerBank, Station pickupStation,
                  Reservation reservation, PricingPlan plan, Instant startTime) {
        this.reference = reference;
        this.user = user;
        this.powerBank = powerBank;
        this.pickupStation = pickupStation;
        this.reservation = reservation;
        this.pricingPlan = plan;
        this.startTime = startTime;
    }

    public Long getId() { return id; }
    public String getReference() { return reference; }
    public UserAccount getUser() { return user; }
    public PowerBank getPowerBank() { return powerBank; }
    public Station getPickupStation() { return pickupStation; }
    public Reservation getReservation() { return reservation; }
    public RentalStatus getStatus() { return status; }
    public void setStatus(RentalStatus status) { this.status = status; }
    public Instant getStartTime() { return startTime; }
    public Instant getEndTime() { return endTime; }
    public Integer getDurationMinutes() { return durationMinutes; }
    public BigDecimal getEstimatedCost() { return estimatedCost; }
    public BigDecimal getFinalCost() { return finalCost; }

    public BigDecimal getReservationFee() { return reservationFee; }
    public void setReservationFee(BigDecimal value) { this.reservationFee = value; }
    public BigDecimal getLateFee() { return lateFee; }
    public void setLateFee(BigDecimal value) { this.lateFee = value; }
    public Integer getPlannedMinutes() { return plannedMinutes; }
    public void setPlannedMinutes(Integer value) { this.plannedMinutes = value; }
    public BigDecimal getPrepaidAmount() { return prepaidAmount; }
    public void setPrepaidAmount(BigDecimal value) { this.prepaidAmount = value; }
    public BigDecimal getOutstandingAmount() { return outstandingAmount; }
    public void setOutstandingAmount(BigDecimal value) { this.outstandingAmount = value; }
    public Instant getBalanceWarnedAt() { return balanceWarnedAt; }
    public void setBalanceWarnedAt(Instant value) { this.balanceWarnedAt = value; }

    public void complete(Instant end, int minutes, BigDecimal cost) {
        this.status = RentalStatus.COMPLETED;
        this.endTime = end;
        this.durationMinutes = minutes;
        this.estimatedCost = cost;
        this.finalCost = cost;
    }
}
