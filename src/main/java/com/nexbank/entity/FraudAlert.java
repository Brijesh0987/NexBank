
package com.nexbank.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.Objects;

@Entity
@Table(
        name = "fraud_alerts",
        indexes = {
                @Index(
                        name = "idx_fraud_alert_status",
                        columnList = "status"
                ),
                @Index(
                        name = "idx_fraud_alert_risk_created",
                        columnList = "risk_level, created_at"
                )
        },
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_fraud_alert_transaction",
                        columnNames = "transaction_id"
                )
        }
)
public class FraudAlert {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "transaction_id",
            nullable = false,
            updatable = false
    )
    private BankTransaction transaction;

    @Column(nullable = false)
    private Integer riskScore;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private FraudRiskLevel riskLevel;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private FraudDecision decision;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private FraudAlertStatus status;

    @Column(nullable = false, length = 2000)
    private String reasons;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    private LocalDateTime reviewStartedAt;

    private LocalDateTime resolvedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "review_started_by_user_id")
    private User reviewStartedBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "resolved_by_user_id")
    private User resolvedBy;

    @Column(length = 1000)
    private String reviewNotes;

    @Version
    private Long version;

    // Required by JPA
    protected FraudAlert() {
    }

    // Constructor for creating a fraud alert
    public FraudAlert(
            BankTransaction transaction,
            Integer riskScore,
            FraudRiskLevel riskLevel,
            FraudDecision decision,
            String reasons
    ) {

        this.transaction = Objects.requireNonNull(
                transaction,
                "Transaction is required."
        );

        validateRiskScore(riskScore);
        this.riskScore = riskScore;

        this.riskLevel = Objects.requireNonNull(
                riskLevel,
                "Risk level is required."
        );

        this.decision = Objects.requireNonNull(
                decision,
                "Fraud decision is required."
        );

        if (decision == FraudDecision.ALLOW) {
            throw new IllegalArgumentException(
                    "An alert cannot be created for an allowed transaction."
            );
        }

        if (reasons == null || reasons.isBlank()) {
            throw new IllegalArgumentException(
                    "Fraud alert must contain at least one reason."
            );
        }

        if (reasons.length() > 2000) {
            throw new IllegalArgumentException(
                    "Fraud reasons cannot exceed 2000 characters."
            );
        }

        this.reasons = reasons.trim();
        this.status = FraudAlertStatus.OPEN;
        this.createdAt = LocalDateTime.now();
    }

    private void validateRiskScore(Integer riskScore) {

        if (riskScore == null || riskScore < 0 || riskScore > 100) {
            throw new IllegalArgumentException(
                    "Fraud risk score must be between 0 and 100."
            );
        }
    }

    // Move an open alert into investigation.
    // Retained for backward compatibility with existing tests.
    public void startReview() {

        if (this.status != FraudAlertStatus.OPEN) {
            throw new IllegalStateException(
                    "Only open alerts can enter review."
            );
        }

        this.status = FraudAlertStatus.UNDER_REVIEW;
        this.reviewStartedAt = LocalDateTime.now();
    }

    // Start investigation and record the administrator.
    public void startReview(User investigator) {

        Objects.requireNonNull(
                investigator,
                "Investigator is required."
        );

        startReview();
        this.reviewStartedBy = investigator;
    }

    // Mark an investigated alert as confirmed fraud.
    // Retained for backward compatibility with existing tests.
    public void confirmFraud(String notes) {

        ensureUnderReview();

        this.status = FraudAlertStatus.CONFIRMED_FRAUD;
        this.reviewNotes = validateReviewNotes(notes);
        this.resolvedAt = LocalDateTime.now();
    }

    // Confirm fraud and record the administrator.
    public void confirmFraud(User investigator, String notes) {

        Objects.requireNonNull(
                investigator,
                "Investigator is required."
        );

        confirmFraud(notes);
        this.resolvedBy = investigator;
    }

    // Mark an investigated alert as a false positive.
    // Retained for backward compatibility with existing tests.
    public void markFalsePositive(String notes) {

        ensureUnderReview();

        this.status = FraudAlertStatus.FALSE_POSITIVE;
        this.reviewNotes = validateReviewNotes(notes);
        this.resolvedAt = LocalDateTime.now();
    }

    // Mark false positive and record the administrator.
    public void markFalsePositive(User investigator, String notes) {

        Objects.requireNonNull(
                investigator,
                "Investigator is required."
        );

        markFalsePositive(notes);
        this.resolvedBy = investigator;
    }

    private void ensureUnderReview() {

        if (this.status != FraudAlertStatus.UNDER_REVIEW) {
            throw new IllegalStateException(
                    "Alert must be under review before it can be resolved."
            );
        }
    }

    private String validateReviewNotes(String notes) {

        if (notes != null && notes.length() > 1000) {
            throw new IllegalArgumentException(
                    "Review notes cannot exceed 1000 characters."
            );
        }

        return notes == null || notes.isBlank()
                ? null
                : notes.trim();
    }

    // Getters

    public Long getId() {
        return id;
    }

    public BankTransaction getTransaction() {
        return transaction;
    }

    public Integer getRiskScore() {
        return riskScore;
    }

    public FraudRiskLevel getRiskLevel() {
        return riskLevel;
    }

    public FraudDecision getDecision() {
        return decision;
    }

    public FraudAlertStatus getStatus() {
        return status;
    }

    public String getReasons() {
        return reasons;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getReviewStartedAt() {
        return reviewStartedAt;
    }

    public LocalDateTime getResolvedAt() {
        return resolvedAt;
    }

    public User getReviewStartedBy() {
        return reviewStartedBy;
    }

    public User getResolvedBy() {
        return resolvedBy;
    }

    public String getReviewNotes() {
        return reviewNotes;
    }

    public Long getVersion() {
        return version;
    }
}
