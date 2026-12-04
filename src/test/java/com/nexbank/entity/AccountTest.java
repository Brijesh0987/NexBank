
package com.nexbank.entity;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class AccountTest {

    private Account account;

    @BeforeEach
    void setUp() {

        User user = new User(
                "Alex Morgan",
                "alex@example.com",
                "hashed-password",
                "+919876543210"
        );

        account = new Account(
                "123456789012",
                user,
                AccountType.SAVINGS
        );
    }

    @Test
    void newAccount_shouldStartWithZeroBalance() {

        assertEquals(
                new BigDecimal("0.00"),
                account.getBalance()
        );

        assertEquals(AccountStatus.ACTIVE, account.getStatus());
        assertEquals("INR", account.getCurrency());
        assertEquals(AccountType.SAVINGS, account.getAccountType());
    }

    @Test
    void credit_shouldIncreaseAccountBalance() {

        account.credit(new BigDecimal("1000.00"));

        assertEquals(
                new BigDecimal("1000.00"),
                account.getBalance()
        );
    }

    @Test
    void debit_shouldDecreaseAccountBalance() {

        account.credit(new BigDecimal("1000.00"));
        account.debit(new BigDecimal("300.00"));

        assertEquals(
                new BigDecimal("700.00"),
                account.getBalance()
        );
    }

    @Test
    void debit_shouldRejectInsufficientBalance() {

        account.credit(new BigDecimal("500.00"));

        assertThrows(
                IllegalStateException.class,
                () -> account.debit(new BigDecimal("600.00"))
        );

        assertEquals(
                new BigDecimal("500.00"),
                account.getBalance()
        );
    }

    @Test
    void credit_shouldRejectZeroAmount() {

        assertThrows(
                IllegalArgumentException.class,
                () -> account.credit(BigDecimal.ZERO)
        );
    }

    @Test
    void debit_shouldRejectNegativeAmount() {

        assertThrows(
                IllegalArgumentException.class,
                () -> account.debit(new BigDecimal("-100.00"))
        );
    }

    @Test
    void credit_shouldRejectMoreThanTwoDecimalPlaces() {

        assertThrows(
                IllegalArgumentException.class,
                () -> account.credit(new BigDecimal("100.001"))
        );
    }

    @Test
    void debit_shouldRejectNullAmount() {

        assertThrows(
                IllegalArgumentException.class,
                () -> account.debit(null)
        );
    }
}
