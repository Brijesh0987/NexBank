
package com.nexbank.dto;

import com.nexbank.entity.FraudAlert;
import com.nexbank.entity.FraudAlertStatus;
import com.nexbank.entity.FraudDecision;
import com.nexbank.entity.FraudRiskLevel;
import com.nexbank.entity.TransactionStatus;
import com.nexbank.entity.TransactionType;

import java.time.LocalDateTime;

public record FraudAlertResponse(

        Long alertId,

        Long transactionId,

        String transactionReference,

        TransactionType transactionType,

        TransactionStatus transactionStatus,

        Integer riskScore,

        FraudRiskLevel riskLevel,

        FraudDecision decision,

        FraudAlertStatus alertStatus,

        String reasons,

        LocalDateTime createdAt,

        LocalDateTime resolvedAt,

        String reviewNotes

) {

    public static FraudAlertResponse from(FraudAlert alert) {

        return new FraudAlertResponse(
                alert.getId(),
                alert.getTransaction().getId(),
                alert.getTransaction().getTransactionReference(),
                alert.getTransaction().getTransactionType(),
                alert.getTransaction().getStatus(),
                alert.getRiskScore(),
                alert.getRiskLevel(),
                alert.getDecision(),
                alert.getStatus(),
                alert.getReasons(),
                alert.getCreatedAt(),
                alert.getResolvedAt(),
                alert.getReviewNotes()
        );
    }
}
