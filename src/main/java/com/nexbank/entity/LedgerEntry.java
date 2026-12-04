
package com.nexbank.entity;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;

@Entity
@Table(
        name = "ledger_entries",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_ledger_transaction_line",
                        columnNames = {"transaction_id", "line_number"}
                )
        },
        indexes = {
                @Index(
                        name = "idx_ledger_account_created",
                        columnList = "ledger_account_id, created_at"
                )
        }
)
public class LedgerEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "transaction_id",
            nullable = false,
            updatable = false
    )
    private BankTransaction transaction;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "ledger_account_id",
            nullable = false,
            updatable = false
    )
    private LedgerAccount ledgerAccount;

    @Column(name = "line_number", nullable = false, updatable = false)
    private Integer lineNumber;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10, updatable = false)
    private LedgerSide side;

    @Column(
            nullable = false,
            precision = 19,
            scale = 2,
            updatable = false
    )
    private BigDecimal amount;

    @Column(nullable = false, length = 3, updatable = false)
    private String currency;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected LedgerEntry() {
        // Required by JPA
    }

    public LedgerEntry(
            BankTransaction transaction,
            LedgerAccount ledgerAccount,
            Integer lineNumber,
            LedgerSide side,
            BigDecimal amount
    ) {
        if (transaction == null) {
            throw new IllegalArgumentException("Transaction is required");
        }

        if (ledgerAccount == null) {
            throw new IllegalArgumentException("Ledger account is required");
        }

        if (lineNumber == null || lineNumber < 1) {
            throw new IllegalArgumentException(
                    "Line number must be at least 1"
            );
        }

        if (side == null) {
            throw new IllegalArgumentException("Ledger side is required");
        }

        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException(
                    "Ledger amount must be positive"
            );
        }

        if (amount.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException(
                    "Ledger amount cannot have more than two decimal places"
            );
        }

        BigDecimal normalizedAmount =
                amount.setScale(2, RoundingMode.UNNECESSARY);

        if (normalizedAmount.precision() > 19) {
            throw new IllegalArgumentException(
                    "Ledger amount exceeds the supported precision"
            );
        }

        String transactionCurrency = transaction.getCurrency();
        String ledgerCurrency = ledgerAccount.getCurrency();

        if (!transactionCurrency.equals(ledgerCurrency)) {
            throw new IllegalArgumentException(
                    "Transaction and ledger account currencies must match"
            );
        }

        if (normalizedAmount.compareTo(transaction.getAmount()) != 0) {
            throw new IllegalArgumentException(
                    "Ledger amount must match the transaction amount"
            );
        }

        this.transaction = transaction;
        this.ledgerAccount = ledgerAccount;
        this.lineNumber = lineNumber;
        this.side = side;
        this.amount = normalizedAmount;
        this.currency = transactionCurrency;
    }

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public BankTransaction getTransaction() {
        return transaction;
    }

    public LedgerAccount getLedgerAccount() {
        return ledgerAccount;
    }

    public Integer getLineNumber() {
        return lineNumber;
    }

    public LedgerSide getSide() {
        return side;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrency() {
        return currency;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
