
package com.nexbank.entity;
import com.nexbank.exception.InsufficientFundsException;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(
        name = "accounts",
        indexes = {
                @Index(name = "idx_account_user", columnList = "user_id")
        }
)
public class Account {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(
            name = "account_number",
            nullable = false,
            unique = true,
            length = 12
    )
    private String accountNumber;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AccountType accountType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AccountStatus status;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal balance;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Version
    private Long version;

    // Required by JPA
    protected Account() {
    }

    // Constructor for opening a new account
    public Account(String accountNumber, User user, AccountType accountType) {
        this.accountNumber = accountNumber;
        this.user = user;
        this.accountType = accountType;
        this.status = AccountStatus.ACTIVE;
        this.balance = new BigDecimal("0.00");
        this.currency = "INR";
    }

    // Automatically set creation timestamp
    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
    }

    // Account balance operations

    public void credit(BigDecimal amount) {

        validatePositiveAmount(amount);
        ensureAccountIsActive();

        this.balance = this.balance.add(amount);
    }

    public void debit(BigDecimal amount) {

        validatePositiveAmount(amount);
        ensureAccountIsActive();

        if (this.balance.compareTo(amount) < 0) {
            throw new InsufficientFundsException(
                    "Insufficient account balance."
            );
        }
        this.balance = this.balance.subtract(amount);
    }

    private void validatePositiveAmount(BigDecimal amount) {

        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Amount must be greater than zero.");
        }

        if (amount.scale() > 2) {
            throw new IllegalArgumentException("Amount cannot have more than two decimal places.");
        }
    }

    private void ensureAccountIsActive() {

        if (this.status != AccountStatus.ACTIVE) {
            throw new IllegalStateException("Account is not active.");
        }
    }

    // Getters

    public Long getId() {
        return id;
    }

    public String getAccountNumber() {
        return accountNumber;
    }

    public User getUser() {
        return user;
    }

    public AccountType getAccountType() {
        return accountType;
    }

    public AccountStatus getStatus() {
        return status;
    }

    public BigDecimal getBalance() {
        return balance;
    }

    public String getCurrency() {
        return currency;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public Long getVersion() {
        return version;
    }
}
