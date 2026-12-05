
package com.nexbank.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.Objects;

@Entity
@Table(
        name = "fraud_investigation_events",
        indexes = {
                @Index(
                        name = "idx_fraud_event_alert_time",
                        columnList = "fraud_alert_id, occurred_at"
                ),
                @Index(
                        name = "idx_fraud_event_investigator",
                        columnList = "investigator_id"
                )
        }
)
public class FraudInvestigationEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "fraud_alert_id",
            nullable = false,
            updatable = false
    )
    private FraudAlert fraudAlert;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "investigator_id",
            nullable = false,
            updatable = false
    )
    private User investigator;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40, updatable = false)
    private FraudInvestigationAction action;

    @Column(length = 1000, updatable = false)
    private String notes;

    @Column(nullable = false, updatable = false)
    private LocalDateTime occurredAt;

    // Required by JPA
    protected FraudInvestigationEvent() {
    }

    public FraudInvestigationEvent(
            FraudAlert fraudAlert,
            User investigator,
            FraudInvestigationAction action,
            String notes
    ) {

        this.fraudAlert = Objects.requireNonNull(
                fraudAlert,
                "Fraud alert is required."
        );

        this.investigator = Objects.requireNonNull(
                investigator,
                "Investigator is required."
        );

        this.action = Objects.requireNonNull(
                action,
                "Investigation action is required."
        );

        if (notes != null && notes.length() > 1000) {
            throw new IllegalArgumentException(
                    "Investigation notes cannot exceed 1000 characters."
            );
        }

        this.notes = notes == null || notes.isBlank()
                ? null
                : notes.trim();

        this.occurredAt = LocalDateTime.now();
    }

    // Getters

    public Long getId() {
        return id;
    }

    public FraudAlert getFraudAlert() {
        return fraudAlert;
    }

    public User getInvestigator() {
        return investigator;
    }

    public FraudInvestigationAction getAction() {
        return action;
    }

    public String getNotes() {
        return notes;
    }

    public LocalDateTime getOccurredAt() {
        return occurredAt;
    }
}
