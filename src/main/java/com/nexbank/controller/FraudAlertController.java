
package com.nexbank.controller;

import com.nexbank.dto.FraudAlertResponse;
import com.nexbank.dto.FraudInvestigationEventResponse;
import com.nexbank.dto.FraudInvestigationRequest;

import com.nexbank.service.FraudAlertService;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin/fraud-alerts")
public class FraudAlertController {

    private final FraudAlertService fraudAlertService;

    public FraudAlertController(
            FraudAlertService fraudAlertService
    ) {
        this.fraudAlertService = fraudAlertService;
    }

    // ----------------------------------------------------
    // GET ALL FRAUD ALERTS
    // ----------------------------------------------------

    @GetMapping
    public ResponseEntity<List<FraudAlertResponse>> getAllAlerts() {

        List<FraudAlertResponse> responses =
                fraudAlertService.getAllAlerts()
                        .stream()
                        .map(FraudAlertResponse::from)
                        .toList();

        return ResponseEntity.ok(responses);
    }

    // ----------------------------------------------------
    // GET INDIVIDUAL FRAUD ALERT
    // ----------------------------------------------------

    @GetMapping("/{alertId}")
    public ResponseEntity<FraudAlertResponse> getAlertById(
            @PathVariable Long alertId
    ) {

        FraudAlertResponse response =
                FraudAlertResponse.from(
                        fraudAlertService.getAlertById(alertId)
                );

        return ResponseEntity.ok(response);
    }

    // ----------------------------------------------------
    // GET INVESTIGATION HISTORY
    // ----------------------------------------------------

    @GetMapping("/{alertId}/history")
    public ResponseEntity<List<FraudInvestigationEventResponse>>
    getInvestigationHistory(
            @PathVariable Long alertId
    ) {

        List<FraudInvestigationEventResponse> responses =
                fraudAlertService.getInvestigationHistory(alertId)
                        .stream()
                        .map(FraudInvestigationEventResponse::from)
                        .toList();

        return ResponseEntity.ok(responses);
    }

    // ----------------------------------------------------
    // START INVESTIGATION
    // ----------------------------------------------------

    @PostMapping("/{alertId}/start")
    public ResponseEntity<FraudAlertResponse> startInvestigation(
            @PathVariable Long alertId,
            @AuthenticationPrincipal Jwt jwt
    ) {

        Long investigatorId = getAuthenticatedUserId(jwt);

        FraudAlertResponse response =
                FraudAlertResponse.from(
                        fraudAlertService.startInvestigation(
                                alertId,
                                investigatorId
                        )
                );

        return ResponseEntity.ok(response);
    }

    // ----------------------------------------------------
    // CONFIRM FRAUD
    // ----------------------------------------------------

    @PostMapping("/{alertId}/confirm-fraud")
    public ResponseEntity<FraudAlertResponse> confirmFraud(
            @PathVariable Long alertId,

            @AuthenticationPrincipal Jwt jwt,

            @Valid @RequestBody
            FraudInvestigationRequest request
    ) {

        Long investigatorId = getAuthenticatedUserId(jwt);

        FraudAlertResponse response =
                FraudAlertResponse.from(
                        fraudAlertService.confirmFraud(
                                alertId,
                                investigatorId,
                                request.notes()
                        )
                );

        return ResponseEntity.ok(response);
    }

    // ----------------------------------------------------
    // MARK FALSE POSITIVE AND RELEASE TRANSACTION
    // ----------------------------------------------------

    @PostMapping("/{alertId}/false-positive")
    public ResponseEntity<FraudAlertResponse> markFalsePositive(
            @PathVariable Long alertId,

            @AuthenticationPrincipal Jwt jwt,

            @Valid @RequestBody
            FraudInvestigationRequest request
    ) {

        Long investigatorId = getAuthenticatedUserId(jwt);

        FraudAlertResponse response =
                FraudAlertResponse.from(
                        fraudAlertService.markFalsePositive(
                                alertId,
                                investigatorId,
                                request.notes()
                        )
                );

        return ResponseEntity.ok(response);
    }

    // ----------------------------------------------------
    // AUTHENTICATED ADMINISTRATOR
    // ----------------------------------------------------

    private Long getAuthenticatedUserId(Jwt jwt) {

        if (jwt == null) {
            throw new IllegalStateException(
                    "Authenticated administrator information is unavailable."
            );
        }

        Object claim = jwt.getClaim("userId");

        Long userId = null;

        if (claim instanceof Number number) {
            userId = number.longValue();
        } else if (claim instanceof String value) {
            try {
                userId = Long.parseLong(value);
            } catch (NumberFormatException exception) {
                throw new IllegalStateException(
                        "Authenticated token contains an invalid administrator ID."
                );
            }
        }

        if (userId == null || userId <= 0) {
            throw new IllegalStateException(
                    "Authenticated token does not contain a valid administrator ID."
            );
        }

        return userId;
    }
}
