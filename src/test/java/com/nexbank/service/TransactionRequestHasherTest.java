
package com.nexbank.service;

import com.nexbank.entity.TransactionType;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class TransactionRequestHasherTest {

    private final TransactionRequestHasher hasher =
            new TransactionRequestHasher();

    @Test
    void sameRequestShouldGenerateSameHash() {

        String firstHash = hasher.hash(
                TransactionType.DEPOSIT,
                null,
                "123456789012",
                new BigDecimal("100.00"),
                "INR",
                "Test deposit"
        );

        String secondHash = hasher.hash(
                TransactionType.DEPOSIT,
                null,
                "123456789012",
                new BigDecimal("100.00"),
                "INR",
                "Test deposit"
        );

        assertEquals(firstHash, secondHash);
    }

    @Test
    void differentAmountsShouldGenerateDifferentHashes() {

        String firstHash = hasher.hash(
                TransactionType.DEPOSIT,
                null,
                "123456789012",
                new BigDecimal("100.00"),
                "INR",
                "Test deposit"
        );

        String secondHash = hasher.hash(
                TransactionType.DEPOSIT,
                null,
                "123456789012",
                new BigDecimal("200.00"),
                "INR",
                "Test deposit"
        );

        assertNotEquals(firstHash, secondHash);
    }

    @Test
    void differentTransactionTypesShouldGenerateDifferentHashes() {

        String depositHash = hasher.hash(
                TransactionType.DEPOSIT,
                null,
                "123456789012",
                new BigDecimal("100.00"),
                "INR",
                "Test transaction"
        );

        String withdrawalHash = hasher.hash(
                TransactionType.WITHDRAWAL,
                "123456789012",
                null,
                new BigDecimal("100.00"),
                "INR",
                "Test transaction"
        );

        assertNotEquals(depositHash, withdrawalHash);
    }

    @Test
    void currencyAndDescriptionNormalizationShouldBeConsistent() {

        String firstHash = hasher.hash(
                TransactionType.DEPOSIT,
                null,
                "123456789012",
                new BigDecimal("100.00"),
                "INR",
                "Test deposit"
        );

        String secondHash = hasher.hash(
                TransactionType.DEPOSIT,
                null,
                "123456789012",
                new BigDecimal("100.00"),
                " inr ",
                " Test deposit "
        );

        assertEquals(firstHash, secondHash);
    }
}
