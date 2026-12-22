package com.powerbank.feature.admin.data;

import jakarta.persistence.*;

import java.time.Instant;
import com.powerbank.feature.returnflow.data.RentalReturn;

/** One staff decision on a return. Kept as history, one row per decision. */
@Entity
@Table(name = "manual_reviews")
public class ManualReview {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "return_id", nullable = false)
    private RentalReturn rentalReturn;

    @Column(name = "reviewer_id")
    private Long reviewerId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private ReviewDecision decision;

    @Column(columnDefinition = "TEXT")
    private String notes;

    /** The money this decision took from the customer; null on decisions that took none. */
    @Column(name = "amount", precision = 10, scale = 2)
    private java.math.BigDecimal amount;

    @Column(name = "created_at", insertable = false, updatable = false)
    private Instant createdAt;

    protected ManualReview() {}

    public ManualReview(RentalReturn rentalReturn, Long reviewerId, ReviewDecision decision, String notes) {
        this(rentalReturn, reviewerId, decision, notes, null);
    }

    public ManualReview(RentalReturn rentalReturn, Long reviewerId, ReviewDecision decision, String notes,
                        java.math.BigDecimal amount) {
        this.rentalReturn = rentalReturn;
        this.reviewerId = reviewerId;
        this.decision = decision;
        this.notes = notes;
        this.amount = amount;
    }

    public java.math.BigDecimal getAmount() { return amount; }
}
