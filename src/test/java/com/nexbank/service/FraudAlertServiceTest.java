
package com.nexbank.service;

import com.nexbank.dto.FraudAnalysisResult;

import com.nexbank.entity.BankTransaction;
import com.nexbank.entity.FraudAlert;
import com.nexbank.entity.FraudAlertStatus;
import com.nexbank.entity.FraudDecision;
import com.nexbank.entity.FraudInvestigationAction;
import com.nexbank.entity.FraudInvestigationEvent;
import com.nexbank.entity.FraudRiskLevel;
import com.nexbank.entity.User;
import com.nexbank.entity.UserRole;

import com.nexbank.repository.FraudAlertRepository;
import com.nexbank.repository.FraudInvestigationEventRepository;
import com.nexbank.repository.UserRepository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FraudAlertServiceTest {

    @Mock
    private FraudAlertRepository fraudAlertRepository;

    @Mock
    private FraudInvestigationEventRepository eventRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private ReviewedTransactionExecutionService
            reviewedTransactionExecutionService;

    @InjectMocks
    private FraudAlertService fraudAlertService;

    // ----------------------------------------------------
    // TEST HELPERS
    // ----------------------------------------------------

    private BankTransaction createSavedTransaction() {

        BankTransaction transaction = mock(BankTransaction.class);

        when(transaction.getId()).thenReturn(100L);

        return transaction;
    }

    private User createAdmin() {

        return new User(
                "NexBank Admin",
                "admin@nexbank.example",
                "test-password-hash",
                "9876543210",
                UserRole.ADMIN
        );
    }

    private FraudAlert createReviewAlert(
            BankTransaction transaction,
            User admin
    ) {

        FraudAlert alert = new FraudAlert(
                transaction,
                65,
                FraudRiskLevel.HIGH,
                FraudDecision.REVIEW,
                "Suspicious transaction detected"
        );

        alert.startReview(admin);

        return alert;
    }

    // ----------------------------------------------------
    // FRAUD ALERT CREATION TESTS
    // ----------------------------------------------------

    @Test
    void highRiskAnalysisShouldCreateFraudAlert() {

        BankTransaction transaction = createSavedTransaction();

        FraudAnalysisResult analysis = new FraudAnalysisResult(
                65,
                FraudRiskLevel.HIGH,
                FraudDecision.REVIEW,
                List.of(
                        "Large transaction amount",
                        "High transaction frequency",
                        "First-time recipient"
                )
        );

        when(fraudAlertRepository.findByTransaction_Id(100L))
                .thenReturn(Optional.empty());

        when(fraudAlertRepository.save(any(FraudAlert.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        Optional<FraudAlert> result =
                fraudAlertService.recordIfRequired(
                        transaction,
                        analysis
                );

        assertTrue(result.isPresent());

        FraudAlert alert = result.orElseThrow();

        assertEquals(65, alert.getRiskScore());
        assertEquals(FraudRiskLevel.HIGH, alert.getRiskLevel());
        assertEquals(FraudDecision.REVIEW, alert.getDecision());
        assertEquals(FraudAlertStatus.OPEN, alert.getStatus());

        assertTrue(
                alert.getReasons().contains("Large transaction amount")
        );

        verify(fraudAlertRepository).save(any(FraudAlert.class));
    }

    @Test
    void criticalRiskAnalysisShouldCreateBlockingAlert() {

        BankTransaction transaction = createSavedTransaction();

        FraudAnalysisResult analysis = new FraudAnalysisResult(
                95,
                FraudRiskLevel.CRITICAL,
                FraudDecision.BLOCK,
                List.of(
                        "Extremely large transaction",
                        "Suspicious transaction frequency"
                )
        );

        when(fraudAlertRepository.findByTransaction_Id(100L))
                .thenReturn(Optional.empty());

        when(fraudAlertRepository.save(any(FraudAlert.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        Optional<FraudAlert> result =
                fraudAlertService.recordIfRequired(
                        transaction,
                        analysis
                );

        assertTrue(result.isPresent());

        FraudAlert alert = result.orElseThrow();

        assertEquals(95, alert.getRiskScore());
        assertEquals(FraudRiskLevel.CRITICAL, alert.getRiskLevel());
        assertEquals(FraudDecision.BLOCK, alert.getDecision());
        assertEquals(FraudAlertStatus.OPEN, alert.getStatus());
    }

    @Test
    void lowRiskAnalysisShouldNotCreateFraudAlert() {

        BankTransaction transaction = createSavedTransaction();

        FraudAnalysisResult analysis = new FraudAnalysisResult(
                0,
                FraudRiskLevel.LOW,
                FraudDecision.ALLOW,
                List.of("No suspicious activity was detected.")
        );

        Optional<FraudAlert> result =
                fraudAlertService.recordIfRequired(
                        transaction,
                        analysis
                );

        assertTrue(result.isEmpty());

        verifyNoInteractions(fraudAlertRepository);
    }

    @Test
    void existingAlertShouldNotBeDuplicated() {

        BankTransaction transaction = createSavedTransaction();

        FraudAnalysisResult analysis = new FraudAnalysisResult(
                65,
                FraudRiskLevel.HIGH,
                FraudDecision.REVIEW,
                List.of("Suspicious transaction")
        );

        FraudAlert existingAlert = mock(FraudAlert.class);

        when(fraudAlertRepository.findByTransaction_Id(100L))
                .thenReturn(Optional.of(existingAlert));

        Optional<FraudAlert> result =
                fraudAlertService.recordIfRequired(
                        transaction,
                        analysis
                );

        assertTrue(result.isPresent());

        assertSame(existingAlert, result.orElseThrow());

        verify(fraudAlertRepository, never())
                .save(any(FraudAlert.class));
    }

    @Test
    void unsavedTransactionShouldBeRejected() {

        BankTransaction transaction = mock(BankTransaction.class);

        when(transaction.getId()).thenReturn(null);

        FraudAnalysisResult analysis = new FraudAnalysisResult(
                65,
                FraudRiskLevel.HIGH,
                FraudDecision.REVIEW,
                List.of("Suspicious transaction")
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> fraudAlertService.recordIfRequired(
                        transaction,
                        analysis
                )
        );

        verifyNoInteractions(fraudAlertRepository);
    }

    @Test
    void nullTransactionShouldBeRejected() {

        FraudAnalysisResult analysis = new FraudAnalysisResult(
                65,
                FraudRiskLevel.HIGH,
                FraudDecision.REVIEW,
                List.of("Suspicious transaction")
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> fraudAlertService.recordIfRequired(
                        null,
                        analysis
                )
        );

        verifyNoInteractions(fraudAlertRepository);
    }

    // ----------------------------------------------------
    // INVESTIGATION TESTS
    // ----------------------------------------------------

    @Test
    void adminShouldBeAbleToStartInvestigation() {

        // Plain mock: this test does not need a transaction ID.
        BankTransaction transaction = mock(BankTransaction.class);

        User admin = createAdmin();

        FraudAlert alert = new FraudAlert(
                transaction,
                65,
                FraudRiskLevel.HIGH,
                FraudDecision.REVIEW,
                "Suspicious transaction"
        );

        when(fraudAlertRepository.findByIdForUpdate(200L))
                .thenReturn(Optional.of(alert));

        when(userRepository.findById(300L))
                .thenReturn(Optional.of(admin));

        FraudAlert result =
                fraudAlertService.startInvestigation(200L, 300L);

        assertEquals(
                FraudAlertStatus.UNDER_REVIEW,
                result.getStatus()
        );

        assertSame(admin, result.getReviewStartedBy());

        assertNotNull(result.getReviewStartedAt());

        ArgumentCaptor<FraudInvestigationEvent> captor =
                ArgumentCaptor.forClass(FraudInvestigationEvent.class);

        verify(eventRepository).save(captor.capture());

        assertEquals(
                FraudInvestigationAction.REVIEW_STARTED,
                captor.getValue().getAction()
        );

        assertSame(admin, captor.getValue().getInvestigator());
    }

    @Test
    void adminShouldBeAbleToConfirmFraud() {

        // Plain mock: this test does not need a transaction ID.
        BankTransaction transaction = mock(BankTransaction.class);

        User admin = createAdmin();

        FraudAlert alert = createReviewAlert(transaction, admin);

        when(fraudAlertRepository.findByIdForUpdate(200L))
                .thenReturn(Optional.of(alert));

        when(userRepository.findById(300L))
                .thenReturn(Optional.of(admin));

        FraudAlert result = fraudAlertService.confirmFraud(
                200L,
                300L,
                "Investigation confirms suspicious activity."
        );

        assertEquals(
                FraudAlertStatus.CONFIRMED_FRAUD,
                result.getStatus()
        );

        assertSame(admin, result.getResolvedBy());

        assertEquals(
                "Investigation confirms suspicious activity.",
                result.getReviewNotes()
        );

        assertNotNull(result.getResolvedAt());

        ArgumentCaptor<FraudInvestigationEvent> captor =
                ArgumentCaptor.forClass(FraudInvestigationEvent.class);

        verify(eventRepository).save(captor.capture());

        assertEquals(
                FraudInvestigationAction.FRAUD_CONFIRMED,
                captor.getValue().getAction()
        );
    }

    @Test
    void falsePositiveShouldReleaseTransactionAndRecordAuditEvent() {

        BankTransaction transaction = createSavedTransaction();

        User admin = createAdmin();

        FraudAlert alert = createReviewAlert(transaction, admin);

        when(fraudAlertRepository.findByIdForUpdate(200L))
                .thenReturn(Optional.of(alert));

        when(userRepository.findById(300L))
                .thenReturn(Optional.of(admin));

        when(reviewedTransactionExecutionService.executeAfterReview(100L))
                .thenReturn(transaction);

        FraudAlert result = fraudAlertService.markFalsePositive(
                200L,
                300L,
                "Customer confirmed this was a legitimate transaction."
        );

        assertEquals(
                FraudAlertStatus.FALSE_POSITIVE,
                result.getStatus()
        );

        assertSame(admin, result.getResolvedBy());

        assertEquals(
                "Customer confirmed this was a legitimate transaction.",
                result.getReviewNotes()
        );

        assertNotNull(result.getResolvedAt());

        verify(reviewedTransactionExecutionService)
                .executeAfterReview(100L);

        ArgumentCaptor<FraudInvestigationEvent> captor =
                ArgumentCaptor.forClass(FraudInvestigationEvent.class);

        verify(eventRepository).save(captor.capture());

        assertEquals(
                FraudInvestigationAction.FALSE_POSITIVE_MARKED,
                captor.getValue().getAction()
        );

        assertSame(admin, captor.getValue().getInvestigator());
    }

    @Test
    void customerMustNotBeAllowedToStartInvestigation() {

        // Plain mock: no transaction ID is required here either.
        BankTransaction transaction = mock(BankTransaction.class);

        User customer = new User(
                "Test Customer",
                "customer@nexbank.example",
                "test-password-hash",
                "9876543211",
                UserRole.CUSTOMER
        );

        FraudAlert alert = new FraudAlert(
                transaction,
                65,
                FraudRiskLevel.HIGH,
                FraudDecision.REVIEW,
                "Suspicious transaction"
        );

        when(fraudAlertRepository.findByIdForUpdate(200L))
                .thenReturn(Optional.of(alert));

        when(userRepository.findById(300L))
                .thenReturn(Optional.of(customer));

        assertThrows(
                IllegalStateException.class,
                () -> fraudAlertService.startInvestigation(200L, 300L)
        );

        assertEquals(FraudAlertStatus.OPEN, alert.getStatus());

        verifyNoInteractions(eventRepository);
    }

    @Test
    void falsePositiveMustNotExecuteTransactionTwice() {

        BankTransaction transaction = createSavedTransaction();

        User admin = createAdmin();

        FraudAlert alert = createReviewAlert(transaction, admin);

        when(fraudAlertRepository.findByIdForUpdate(200L))
                .thenReturn(Optional.of(alert));

        when(userRepository.findById(300L))
                .thenReturn(Optional.of(admin));

        when(reviewedTransactionExecutionService.executeAfterReview(100L))
                .thenReturn(transaction);

        // First resolution succeeds.
        fraudAlertService.markFalsePositive(
                200L,
                300L,
                "Verified legitimate."
        );

        // Second resolution must fail because the alert is already resolved.
        assertThrows(
                IllegalStateException.class,
                () -> fraudAlertService.markFalsePositive(
                        200L,
                        300L,
                        "Attempted duplicate resolution."
                )
        );

        verify(reviewedTransactionExecutionService, times(1))
                .executeAfterReview(100L);
    }
}
