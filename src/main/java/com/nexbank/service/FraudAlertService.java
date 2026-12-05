
package com.nexbank.service;

import com.nexbank.dto.FraudAnalysisResult;

import com.nexbank.entity.BankTransaction;
import com.nexbank.entity.FraudAlert;
import com.nexbank.entity.FraudAlertStatus;
import com.nexbank.entity.FraudDecision;
import com.nexbank.entity.FraudInvestigationAction;
import com.nexbank.entity.FraudInvestigationEvent;
import com.nexbank.entity.User;
import com.nexbank.entity.UserRole;

import com.nexbank.repository.FraudAlertRepository;
import com.nexbank.repository.FraudInvestigationEventRepository;
import com.nexbank.repository.UserRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
@Transactional(readOnly = true)
public class FraudAlertService {

    private final FraudAlertRepository fraudAlertRepository;
    private final FraudInvestigationEventRepository eventRepository;
    private final UserRepository userRepository;
    private final ReviewedTransactionExecutionService
            reviewedTransactionExecutionService;

    public FraudAlertService(
            FraudAlertRepository fraudAlertRepository,
            FraudInvestigationEventRepository eventRepository,
            UserRepository userRepository,
            ReviewedTransactionExecutionService
                    reviewedTransactionExecutionService
    ) {
        this.fraudAlertRepository = fraudAlertRepository;
        this.eventRepository = eventRepository;
        this.userRepository = userRepository;
        this.reviewedTransactionExecutionService =
                reviewedTransactionExecutionService;
    }

    // ----------------------------------------------------
    // FRAUD ALERT CREATION
    // ----------------------------------------------------

    @Transactional
    public Optional<FraudAlert> recordIfRequired(
            BankTransaction transaction,
            FraudAnalysisResult analysis
    ) {

        if (transaction == null) {
            throw new IllegalArgumentException(
                    "Bank transaction is required."
            );
        }

        if (transaction.getId() == null) {
            throw new IllegalArgumentException(
                    "Transaction must be saved before creating a fraud alert."
            );
        }

        if (analysis == null) {
            throw new IllegalArgumentException(
                    "Fraud analysis result is required."
            );
        }

        if (analysis.decision() == FraudDecision.ALLOW) {
            return Optional.empty();
        }

        Optional<FraudAlert> existingAlert =
                fraudAlertRepository.findByTransaction_Id(
                        transaction.getId()
                );

        if (existingAlert.isPresent()) {
            return existingAlert;
        }

        String reasons = String.join(
                "; ",
                analysis.reasons()
        );

        FraudAlert alert = new FraudAlert(
                transaction,
                analysis.riskScore(),
                analysis.riskLevel(),
                analysis.decision(),
                reasons
        );

        return Optional.of(
                fraudAlertRepository.save(alert)
        );
    }

    // ----------------------------------------------------
    // ADMIN ALERT QUERIES
    // ----------------------------------------------------

    public List<FraudAlert> getAllAlerts() {

        return fraudAlertRepository
                .findAllByOrderByCreatedAtDesc();
    }

    public FraudAlert getAlertById(Long alertId) {

        validateAlertId(alertId);

        return fraudAlertRepository.findById(alertId)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Fraud alert was not found."
                        )
                );
    }

    public List<FraudInvestigationEvent> getInvestigationHistory(
            Long alertId
    ) {

        validateAlertId(alertId);

        if (!fraudAlertRepository.existsById(alertId)) {
            throw new IllegalArgumentException(
                    "Fraud alert was not found."
            );
        }

        return eventRepository
                .findAllByFraudAlert_IdOrderByOccurredAtAsc(alertId);
    }

    public List<FraudAlert> getAlertsByStatus(
            FraudAlertStatus status
    ) {

        if (status == null) {
            throw new IllegalArgumentException(
                    "Fraud alert status is required."
            );
        }

        return fraudAlertRepository
                .findAllByStatusOrderByCreatedAtDesc(status);
    }

    // ----------------------------------------------------
    // START INVESTIGATION
    // ----------------------------------------------------

    @Transactional
    public FraudAlert startInvestigation(
            Long alertId,
            Long investigatorId
    ) {

        FraudAlert alert = getAlertForUpdate(alertId);

        User investigator = getAdminInvestigator(investigatorId);

        alert.startReview(investigator);

        fraudAlertRepository.save(alert);

        recordInvestigationEvent(
                alert,
                investigator,
                FraudInvestigationAction.REVIEW_STARTED,
                null
        );

        return alert;
    }

    // ----------------------------------------------------
    // CONFIRM FRAUD
    // ----------------------------------------------------

    @Transactional
    public FraudAlert confirmFraud(
            Long alertId,
            Long investigatorId,
            String notes
    ) {

        FraudAlert alert = getAlertForUpdate(alertId);

        User investigator = getAdminInvestigator(investigatorId);

        alert.confirmFraud(investigator, notes);

        fraudAlertRepository.save(alert);

        recordInvestigationEvent(
                alert,
                investigator,
                FraudInvestigationAction.FRAUD_CONFIRMED,
                notes
        );

        return alert;
    }

    // ----------------------------------------------------
    // MARK FALSE POSITIVE AND RELEASE TRANSACTION
    // ----------------------------------------------------

    @Transactional
    public FraudAlert markFalsePositive(
            Long alertId,
            Long investigatorId,
            String notes
    ) {

        // Lock the alert first.
        FraudAlert alert = getAlertForUpdate(alertId);

        // Verify that the acting user is an administrator.
        User investigator = getAdminInvestigator(investigatorId);

        // The alert must be actively under investigation.
        if (alert.getStatus() != FraudAlertStatus.UNDER_REVIEW) {
            throw new IllegalStateException(
                    "Only alerts under investigation can be marked as false positives."
            );
        }

        // Retrieve the original transaction ID.
        Long transactionId = alert.getTransaction().getId();

        // Execute the held transaction.
        // This joins the current database transaction.
        // The execution service independently verifies
        // REVIEW_REQUIRED status and locks the transaction.
        reviewedTransactionExecutionService.executeAfterReview(
                transactionId
        );

        // Resolve the alert only after financial execution succeeds.
        alert.markFalsePositive(investigator, notes);

        fraudAlertRepository.save(alert);

        // Record the administrative decision.
        recordInvestigationEvent(
                alert,
                investigator,
                FraudInvestigationAction.FALSE_POSITIVE_MARKED,
                notes
        );

        return alert;
    }

    // ----------------------------------------------------
    // TRANSACTION LOOKUP
    // ----------------------------------------------------

    public Optional<FraudAlert> getAlertByTransactionId(
            Long transactionId
    ) {

        if (transactionId == null || transactionId <= 0) {
            throw new IllegalArgumentException(
                    "A valid transaction ID is required."
            );
        }

        return fraudAlertRepository.findByTransaction_Id(
                transactionId
        );
    }

    // ----------------------------------------------------
    // PRIVATE HELPERS
    // ----------------------------------------------------

    private FraudAlert getAlertForUpdate(Long alertId) {

        validateAlertId(alertId);

        return fraudAlertRepository.findByIdForUpdate(alertId)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Fraud alert was not found."
                        )
                );
    }

    private User getAdminInvestigator(Long investigatorId) {

        if (investigatorId == null || investigatorId <= 0) {
            throw new IllegalArgumentException(
                    "A valid investigator ID is required."
            );
        }

        User investigator = userRepository.findById(investigatorId)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Investigator was not found."
                        )
                );

        if (investigator.getRole() != UserRole.ADMIN) {
            throw new IllegalStateException(
                    "Only administrators can investigate fraud alerts."
            );
        }

        return investigator;
    }

    private void recordInvestigationEvent(
            FraudAlert alert,
            User investigator,
            FraudInvestigationAction action,
            String notes
    ) {

        FraudInvestigationEvent event =
                new FraudInvestigationEvent(
                        alert,
                        investigator,
                        action,
                        notes
                );

        eventRepository.save(event);
    }

    private void validateAlertId(Long alertId) {

        if (alertId == null || alertId <= 0) {
            throw new IllegalArgumentException(
                    "A valid fraud alert ID is required."
            );
        }
    }
}
