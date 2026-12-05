
package com.nexbank.service;

import com.nexbank.dto.FraudAnalysisResult;
import com.nexbank.entity.FraudDecision;
import com.nexbank.entity.FraudRiskLevel;
import com.nexbank.entity.TransactionStatus;
import com.nexbank.entity.TransactionType;
import com.nexbank.repository.BankTransactionRepository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FraudDetectionServiceTest {

    @Mock
    private BankTransactionRepository bankTransactionRepository;

    @InjectMocks
    private FraudDetectionService fraudDetectionService;

    private static final Long USER_ID = 7L;

    private static final String RECIPIENT_ACCOUNT = "987654321098";

    private void mockRecentTransactions(long count) {

        when(bankTransactionRepository
                .countByInitiatedBy_IdAndStatusAndCreatedAtAfter(
                        eq(USER_ID),
                        eq(TransactionStatus.COMPLETED),
                        any(LocalDateTime.class)
                )).thenReturn(count);
    }

    @Test
    void normalTransactionShouldHaveLowRiskAndBeAllowed() {

        mockRecentTransactions(0);

        FraudAnalysisResult result =
                fraudDetectionService.analyzeTransaction(
                        USER_ID,
                        new BigDecimal("1000.00"),
                        TransactionType.DEPOSIT,
                        null
                );

        assertEquals(0, result.riskScore());

        assertEquals(FraudRiskLevel.LOW, result.riskLevel());

        assertEquals(FraudDecision.ALLOW, result.decision());

        assertEquals(1, result.reasons().size());

        assertTrue(
                result.reasons().get(0)
                        .contains("No suspicious activity")
        );
    }

    @Test
    void transactionAboveOneLakhShouldReceiveFortyPoints() {

        mockRecentTransactions(0);

        FraudAnalysisResult result =
                fraudDetectionService.analyzeTransaction(
                        USER_ID,
                        new BigDecimal("100000.00"),
                        TransactionType.DEPOSIT,
                        null
                );

        assertEquals(40, result.riskScore());

        assertEquals(FraudRiskLevel.MEDIUM, result.riskLevel());

        assertEquals(FraudDecision.ALLOW, result.decision());

        assertTrue(
                result.reasons().stream()
                        .anyMatch(reason ->
                                reason.contains("₹1,00,000"))
        );
    }

    @Test
    void firstTimeRecipientShouldAddTwentyRiskPoints() {

        mockRecentTransactions(0);

        when(bankTransactionRepository
                .existsByInitiatedBy_IdAndDestinationAccount_AccountNumberAndTransactionTypeAndStatus(
                        USER_ID,
                        RECIPIENT_ACCOUNT,
                        TransactionType.TRANSFER,
                        TransactionStatus.COMPLETED
                )).thenReturn(false);

        FraudAnalysisResult result =
                fraudDetectionService.analyzeTransaction(
                        USER_ID,
                        new BigDecimal("1000.00"),
                        TransactionType.TRANSFER,
                        RECIPIENT_ACCOUNT
                );

        assertEquals(20, result.riskScore());

        assertEquals(FraudRiskLevel.LOW, result.riskLevel());

        assertEquals(FraudDecision.ALLOW, result.decision());

        assertTrue(
                result.reasons().stream()
                        .anyMatch(reason ->
                                reason.contains("first time"))
        );
    }

    @Test
    void fiveRecentTransactionsShouldAddThirtyFivePoints() {

        mockRecentTransactions(5);

        when(bankTransactionRepository
                .existsByInitiatedBy_IdAndDestinationAccount_AccountNumberAndTransactionTypeAndStatus(
                        USER_ID,
                        RECIPIENT_ACCOUNT,
                        TransactionType.TRANSFER,
                        TransactionStatus.COMPLETED
                )).thenReturn(true);

        FraudAnalysisResult result =
                fraudDetectionService.analyzeTransaction(
                        USER_ID,
                        new BigDecimal("1000.00"),
                        TransactionType.TRANSFER,
                        RECIPIENT_ACCOUNT
                );

        assertEquals(35, result.riskScore());

        assertEquals(FraudRiskLevel.MEDIUM, result.riskLevel());

        assertEquals(FraudDecision.ALLOW, result.decision());

        assertTrue(
                result.reasons().stream()
                        .anyMatch(reason ->
                                reason.contains("five or more"))
        );
    }

    @Test
    void multipleSuspiciousIndicatorsShouldBlockTransaction() {

        mockRecentTransactions(5);

        when(bankTransactionRepository
                .existsByInitiatedBy_IdAndDestinationAccount_AccountNumberAndTransactionTypeAndStatus(
                        USER_ID,
                        RECIPIENT_ACCOUNT,
                        TransactionType.TRANSFER,
                        TransactionStatus.COMPLETED
                )).thenReturn(false);

        FraudAnalysisResult result =
                fraudDetectionService.analyzeTransaction(
                        USER_ID,
                        new BigDecimal("100000.00"),
                        TransactionType.TRANSFER,
                        RECIPIENT_ACCOUNT
                );

        // 40 amount points + 35 frequency points
        // + 20 first-time recipient points = 95.
        assertEquals(95, result.riskScore());

        assertEquals(
                FraudRiskLevel.CRITICAL,
                result.riskLevel()
        );

        assertEquals(FraudDecision.BLOCK, result.decision());

        assertEquals(3, result.reasons().size());
    }

    @Test
    void existingRecipientShouldNotReceiveNewRecipientRiskPoints() {

        mockRecentTransactions(0);

        when(bankTransactionRepository
                .existsByInitiatedBy_IdAndDestinationAccount_AccountNumberAndTransactionTypeAndStatus(
                        USER_ID,
                        RECIPIENT_ACCOUNT,
                        TransactionType.TRANSFER,
                        TransactionStatus.COMPLETED
                )).thenReturn(true);

        FraudAnalysisResult result =
                fraudDetectionService.analyzeTransaction(
                        USER_ID,
                        new BigDecimal("1000.00"),
                        TransactionType.TRANSFER,
                        RECIPIENT_ACCOUNT
                );

        assertEquals(0, result.riskScore());

        assertEquals(FraudRiskLevel.LOW, result.riskLevel());

        assertEquals(FraudDecision.ALLOW, result.decision());
    }

    @Test
    void invalidCustomerIdShouldBeRejected() {

        assertThrows(
                IllegalArgumentException.class,
                () -> fraudDetectionService.analyzeTransaction(
                        null,
                        new BigDecimal("1000.00"),
                        TransactionType.DEPOSIT,
                        null
                )
        );

        verifyNoInteractions(bankTransactionRepository);
    }

    @Test
    void zeroTransactionAmountShouldBeRejected() {

        assertThrows(
                IllegalArgumentException.class,
                () -> fraudDetectionService.analyzeTransaction(
                        USER_ID,
                        BigDecimal.ZERO,
                        TransactionType.DEPOSIT,
                        null
                )
        );

        verifyNoInteractions(bankTransactionRepository);
    }
}
