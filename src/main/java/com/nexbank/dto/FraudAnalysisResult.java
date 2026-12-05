
package com.nexbank.dto;

import com.nexbank.entity.FraudDecision;
import com.nexbank.entity.FraudRiskLevel;

import java.util.List;

public record FraudAnalysisResult(

        int riskScore,

        FraudRiskLevel riskLevel,

        FraudDecision decision,

        List<String> reasons

) {

    public FraudAnalysisResult {

        if (riskScore < 0 || riskScore > 100) {
            throw new IllegalArgumentException(
                    "Risk score must be between 0 and 100."
            );
        }

        if (riskLevel == null) {
            throw new IllegalArgumentException(
                    "Risk level is required."
            );
        }

        if (decision == null) {
            throw new IllegalArgumentException(
                    "Fraud decision is required."
            );
        }

        if (reasons == null || reasons.stream().anyMatch(
                reason -> reason == null || reason.isBlank()
        )) {
            throw new IllegalArgumentException(
                    "Fraud analysis reasons must be valid."
            );
        }

        reasons = List.copyOf(reasons);
    }
}
