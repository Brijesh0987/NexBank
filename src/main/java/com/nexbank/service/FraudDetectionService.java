
package com.nexbank.service;

import com.nexbank.dto.FraudAnalysisResult;

import com.nexbank.entity.FraudDecision;
import com.nexbank.entity.FraudRiskLevel;
import com.nexbank.entity.TransactionStatus;
import com.nexbank.entity.TransactionType;

import com.nexbank.repository.BankTransactionRepository;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
public class FraudDetectionService {

    private static final BigDecimal AMOUNT_25K =
            new BigDecimal("25000.00");

    private static final BigDecimal AMOUNT_50K =
            new BigDecimal("50000.00");

    private static final BigDecimal AMOUNT_100K =
            new BigDecimal("100000.00");

    private static final int MEDIUM_AMOUNT_SCORE = 15;
    private static final int HIGH_AMOUNT_SCORE = 25;
    private static final int CRITICAL_AMOUNT_SCORE = 40;

    private static final int FREQUENT_TRANSACTION_SCORE = 20;
    private static final int VERY_FREQUENT_TRANSACTION_SCORE = 35;

    private static final int NEW_RECIPIENT_SCORE = 20;

    private static final int MEDIUM_RISK_THRESHOLD = 30;
    private static final int HIGH_RISK_THRESHOLD = 60;
    private static final int CRITICAL_RISK_THRESHOLD = 80;

    private final BankTransactionRepository bankTransactionRepository;

    public FraudDetectionService(
            BankTransactionRepository bankTransactionRepository
    ) {
        this.bankTransactionRepository = bankTransactionRepository;
    }

    public FraudAnalysisResult analyzeTransaction(
            Long userId,
            BigDecimal amount,
            TransactionType transactionType,
            String destinationAccountNumber
    ) {

        validateInput(userId, amount, transactionType);

        int riskScore = 0;

        List<String> reasons = new ArrayList<>();

        // =====================================================
        // RULE 1: UNUSUALLY LARGE TRANSACTION
        // =====================================================

        if (amount.compareTo(AMOUNT_100K) >= 0) {

            riskScore += CRITICAL_AMOUNT_SCORE;

            reasons.add(
                    "Transaction amount is equal to or above ₹1,00,000."
            );

        } else if (amount.compareTo(AMOUNT_50K) >= 0) {

            riskScore += HIGH_AMOUNT_SCORE;

            reasons.add(
                    "Transaction amount is equal to or above ₹50,000."
            );

        } else if (amount.compareTo(AMOUNT_25K) >= 0) {

            riskScore += MEDIUM_AMOUNT_SCORE;

            reasons.add(
                    "Transaction amount is equal to or above ₹25,000."
            );
        }

        // =====================================================
        // RULE 2: HIGH TRANSACTION FREQUENCY
        // =====================================================

        LocalDateTime tenMinutesAgo =
                LocalDateTime.now().minusMinutes(10);

        long recentTransactionCount =
                bankTransactionRepository
                        .countByInitiatedBy_IdAndStatusAndCreatedAtAfter(
                                userId,
                                TransactionStatus.COMPLETED,
                                tenMinutesAgo
                        );

        if (recentTransactionCount >= 5) {

            riskScore += VERY_FREQUENT_TRANSACTION_SCORE;

            reasons.add(
                    "Customer completed five or more transactions within the last 10 minutes."
            );

        } else if (recentTransactionCount >= 3) {

            riskScore += FREQUENT_TRANSACTION_SCORE;

            reasons.add(
                    "Customer completed three or four transactions within the last 10 minutes."
            );
        }

        // =====================================================
        // RULE 3: FIRST-TIME RECIPIENT
        // =====================================================

        if (transactionType == TransactionType.TRANSFER
                && destinationAccountNumber != null
                && !destinationAccountNumber.isBlank()) {

            boolean previousTransferExists =
                    bankTransactionRepository
                            .existsByInitiatedBy_IdAndDestinationAccount_AccountNumberAndTransactionTypeAndStatus(
                                    userId,
                                    destinationAccountNumber.trim(),
                                    TransactionType.TRANSFER,
                                    TransactionStatus.COMPLETED
                            );

            if (!previousTransferExists) {

                riskScore += NEW_RECIPIENT_SCORE;

                reasons.add(
                        "Customer is transferring money to this recipient for the first time."
                );
            }
        }

        // =====================================================
        // FINAL RISK SCORE
        // =====================================================

        riskScore = Math.min(riskScore, 100);

        FraudRiskLevel riskLevel = determineRiskLevel(riskScore);

        FraudDecision decision = determineDecision(riskScore);

        if (reasons.isEmpty()) {

            reasons.add(
                    "No suspicious activity was detected by the configured rules."
            );
        }

        return new FraudAnalysisResult(
                riskScore,
                riskLevel,
                decision,
                reasons
        );
    }

    // =========================================================
    // RISK LEVEL CLASSIFICATION
    // =========================================================

    private FraudRiskLevel determineRiskLevel(int riskScore) {

        if (riskScore >= CRITICAL_RISK_THRESHOLD) {
            return FraudRiskLevel.CRITICAL;
        }

        if (riskScore >= HIGH_RISK_THRESHOLD) {
            return FraudRiskLevel.HIGH;
        }

        if (riskScore >= MEDIUM_RISK_THRESHOLD) {
            return FraudRiskLevel.MEDIUM;
        }

        return FraudRiskLevel.LOW;
    }

    // =========================================================
    // FRAUD DECISION
    // =========================================================

    private FraudDecision determineDecision(int riskScore) {

        if (riskScore >= CRITICAL_RISK_THRESHOLD) {
            return FraudDecision.BLOCK;
        }

        if (riskScore >= HIGH_RISK_THRESHOLD) {
            return FraudDecision.REVIEW;
        }

        return FraudDecision.ALLOW;
    }

    // =========================================================
    // INPUT VALIDATION
    // =========================================================

    private void validateInput(
            Long userId,
            BigDecimal amount,
            TransactionType transactionType
    ) {

        if (userId == null || userId <= 0) {
            throw new IllegalArgumentException(
                    "A valid customer ID is required."
            );
        }

        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException(
                    "Transaction amount must be greater than zero."
            );
        }

        if (transactionType == null) {
            throw new IllegalArgumentException(
                    "Transaction type is required."
            );
        }
    }
}
