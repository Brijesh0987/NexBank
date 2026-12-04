
package com.nexbank.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Objects;

@Entity
@Table(
        name = "ledger_accounts",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_ledger_account_code",
                        columnNames = "ledger_code"
                ),
                @UniqueConstraint(
                        name = "uk_ledger_account_bank_account",
                        columnNames = "bank_account_id"
                )
        }
)
public class LedgerAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(
            name = "ledger_code",
            nullable = false,
            unique = true,
            length = 64
    )
    private String ledgerCode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private LedgerAccountType accountType;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "bank_account_id", unique = true)
    private Account bankAccount;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    // Required by JPA
    protected LedgerAccount() {
    }

    private LedgerAccount(
            String ledgerCode,
            LedgerAccountType accountType,
            Account bankAccount,
            String currency) {

        this.ledgerCode = ledgerCode;
        this.accountType = accountType;
        this.bankAccount = bankAccount;
        this.currency = currency;
    }

    // Create a ledger account for a customer's bank account
    public static LedgerAccount forCustomerAccount(Account account) {

        Objects.requireNonNull(account, "Bank account cannot be null.");

        return new LedgerAccount(
                "CUSTOMER:" + account.getAccountNumber(),
                LedgerAccountType.CUSTOMER_DEPOSIT,
                account,
                account.getCurrency()
        );
    }

    // Create the system clearing account for a currency
    public static LedgerAccount cashClearing(String currency) {

        Objects.requireNonNull(currency, "Currency cannot be null.");

        String normalizedCurrency =
                currency.trim().toUpperCase(Locale.ROOT);

        if (!normalizedCurrency.matches("[A-Z]{3}")) {
            throw new IllegalArgumentException(
                    "Currency must be a valid three-letter code."
            );
        }

        return new LedgerAccount(
                "CASH_CLEARING:" + normalizedCurrency,
                LedgerAccountType.CASH_CLEARING,
                null,
                normalizedCurrency
        );
    }

    // Automatically set creation timestamp
    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
    }

    // Getters

    public Long getId() {
        return id;
    }

    public String getLedgerCode() {
        return ledgerCode;
    }

    public LedgerAccountType getAccountType() {
        return accountType;
    }

    public Account getBankAccount() {
        return bankAccount;
    }

    public String getCurrency() {
        return currency;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
