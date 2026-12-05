
package com.nexbank.entity;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.Objects;

@Entity
@Table(
        name = "bank_transactions",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_bank_transaction_reference",
                        columnNames = "transaction_reference"
                ),
                @UniqueConstraint(
                        name = "uk_transaction_initiator_idempotency",
                        columnNames = {
                                "initiated_by_user_id",
                                "idempotency_key"
                        }
                )
        },
        indexes = {
                @Index(
                        name = "idx_transaction_source_created",
                        columnList = "source_account_id, created_at"
                ),
                @Index(
                        name = "idx_transaction_destination_created",
                        columnList = "destination_account_id, created_at"
                )
        }
)
public class BankTransaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(
            name = "transaction_reference",
            nullable = false,
            updatable = false,
            length = 36
    )
    private String transactionReference;

    @Column(
            name = "idempotency_key",
            nullable = false,
            updatable = false,
            length = 64
    )
    private String idempotencyKey;

    @Column(
            name = "request_hash",
            nullable = false,
            updatable = false,
            length = 64
    )
    private String requestHash;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "initiated_by_user_id",
            nullable = false,
            updatable = false
    )
    private User initiatedBy;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TransactionType transactionType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TransactionStatus status;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "source_account_id")
    private Account sourceAccount;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "destination_account_id")
    private Account destinationAccount;

    @Column(length = 255)
    private String description;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    private LocalDateTime completedAt;

    private LocalDateTime reversedAt;

    @Version
    private Long version;

    // Required by JPA
    protected BankTransaction() {
    }

    // Constructor for a new financial transaction
    public BankTransaction(
            String transactionReference,
            String idempotencyKey,
            String requestHash,
            User initiatedBy,
            TransactionType transactionType,
            BigDecimal amount,
            String currency,
            Account sourceAccount,
            Account destinationAccount,
            String description) {

        this.transactionReference = requireTransactionReference(
                transactionReference
        );

        this.idempotencyKey = requireIdempotencyKey(idempotencyKey);

        this.requestHash = requireRequestHash(requestHash);

        this.initiatedBy = Objects.requireNonNull(
                initiatedBy,
                "Transaction initiator cannot be null."
        );

        this.transactionType = Objects.requireNonNull(
                transactionType,
                "Transaction type cannot be null."
        );

        this.amount = validateAmount(amount);

        this.currency = normalizeCurrency(currency);

        validateAccountStructure(
                transactionType,
                sourceAccount,
                destinationAccount,
                this.currency
        );

        this.sourceAccount = sourceAccount;
        this.destinationAccount = destinationAccount;

        this.description = description == null
                || description.isBlank()
                ? null
                : description.trim();

        if (this.description != null && this.description.length() > 255) {
            throw new IllegalArgumentException(
                    "Description cannot exceed 255 characters."
            );
        }

        this.status = TransactionStatus.PENDING;
    }

    private String requireTransactionReference(String reference) {

        if (reference == null || reference.isBlank()
                || reference.length() != 36) {

            throw new IllegalArgumentException(
                    "Transaction reference must contain 36 characters."
            );
        }

        return reference;
    }

    private String requireIdempotencyKey(String key) {

        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException(
                    "Idempotency key is required."
            );
        }

        String normalized = key.trim();

        if (normalized.length() < 8 || normalized.length() > 64) {
            throw new IllegalArgumentException(
                    "Idempotency key must contain between 8 and 64 characters."
            );
        }

        return normalized;
    }

    private String requireRequestHash(String hash) {

        if (hash == null || !hash.matches("[a-fA-F0-9]{64}")) {
            throw new IllegalArgumentException(
                    "Request hash must be a valid SHA-256 hexadecimal value."
            );
        }

        return hash.toLowerCase(Locale.ROOT);
    }

    private BigDecimal validateAmount(BigDecimal amount) {

        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException(
                    "Transaction amount must be greater than zero."
            );
        }

        if (amount.scale() > 2 || amount.precision() - amount.scale() > 17) {
            throw new IllegalArgumentException(
                    "Amount must fit the supported monetary precision."
            );
        }

        return amount.setScale(2, RoundingMode.UNNECESSARY);
    }

    private String normalizeCurrency(String currency) {

        if (currency == null) {
            throw new IllegalArgumentException(
                    "Currency is required."
            );
        }

        String normalized = currency.trim().toUpperCase(Locale.ROOT);

        if (!normalized.matches("[A-Z]{3}")) {
            throw new IllegalArgumentException(
                    "Currency must be a three-letter code."
            );
        }

        return normalized;
    }

    private void validateAccountStructure(
            TransactionType type,
            Account source,
            Account destination,
            String currency) {

        switch (type) {

            case DEPOSIT -> {
                if (source != null || destination == null) {
                    throw new IllegalArgumentException(
                            "Deposit requires a destination account only."
                    );
                }
            }

            case WITHDRAWAL -> {
                if (source == null || destination != null) {
                    throw new IllegalArgumentException(
                            "Withdrawal requires a source account only."
                    );
                }
            }

            case TRANSFER -> {
                if (source == null || destination == null) {
                    throw new IllegalArgumentException(
                            "Transfer requires both source and destination accounts."
                    );
                }

                if (source == destination
                        || (source.getId() != null
                        && source.getId().equals(destination.getId()))) {

                    throw new IllegalArgumentException(
                            "Source and destination accounts must be different."
                    );
                }
            }
        }

        if (source != null && !currency.equals(source.getCurrency())) {
            throw new IllegalArgumentException(
                    "Source account currency does not match the transaction."
            );
        }

        if (destination != null
                && !currency.equals(destination.getCurrency())) {

            throw new IllegalArgumentException(
                    "Destination account currency does not match the transaction."
            );
        }
    }

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
    }

    // Mark transaction completed after all ledger entries are created
    public void markCompleted() {

        if (this.status != TransactionStatus.PENDING) {
            throw new IllegalStateException(
                    "Only pending transactions can be completed."
            );
        }

        this.status = TransactionStatus.COMPLETED;
        this.completedAt = LocalDateTime.now();
    }
    // Complete a transaction after an administrator approves its review.
    public void markCompletedAfterReview() {

        if (this.status != TransactionStatus.REVIEW_REQUIRED) {
            throw new IllegalStateException(
                    "Only review-required transactions can be completed after investigation."
            );
        }

        this.status = TransactionStatus.COMPLETED;
        this.completedAt = LocalDateTime.now();
    }

    public void markReviewRequired() {

        if (this.status != TransactionStatus.PENDING) {
            throw new IllegalStateException(
                    "Only pending transactions can require review."
            );
        }

        this.status = TransactionStatus.REVIEW_REQUIRED;
    }

    public void markBlocked() {

        if (this.status != TransactionStatus.PENDING) {
            throw new IllegalStateException(
                    "Only pending transactions can be blocked."
            );
        }

        this.status = TransactionStatus.BLOCKED;
    }


    // Mark original transaction reversed after compensating entries are posted
    public void markReversed() {

        if (this.status != TransactionStatus.COMPLETED) {
            throw new IllegalStateException(
                    "Only completed transactions can be reversed."
            );
        }

        this.status = TransactionStatus.REVERSED;
        this.reversedAt = LocalDateTime.now();
    }

    // Getters

    public Long getId() {
        return id;
    }

    public String getTransactionReference() {
        return transactionReference;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public String getRequestHash() {
        return requestHash;
    }

    public User getInitiatedBy() {
        return initiatedBy;
    }

    public TransactionType getTransactionType() {
        return transactionType;
    }

    public TransactionStatus getStatus() {
        return status;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrency() {
        return currency;
    }

    public Account getSourceAccount() {
        return sourceAccount;
    }

    public Account getDestinationAccount() {
        return destinationAccount;
    }

    public String getDescription() {
        return description;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getCompletedAt() {
        return completedAt;
    }

    public LocalDateTime getReversedAt() {
        return reversedAt;
    }

    public Long getVersion() {
        return version;
    }
}
