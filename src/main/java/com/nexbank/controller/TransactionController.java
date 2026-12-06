package com.nexbank.controller;

import com.nexbank.dto.DepositRequest;
import com.nexbank.dto.WithdrawalRequest;
import com.nexbank.dto.TransferRequest;
import com.nexbank.dto.TransactionResponse;

import com.nexbank.service.TransactionService;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/transactions")
public class TransactionController {

    private final TransactionService transactionService;

    public TransactionController(
            TransactionService transactionService
    ) {
        this.transactionService = transactionService;
    }

    // =========================================================
    // TRANSACTION HISTORY API
    // =========================================================

    @GetMapping
    public ResponseEntity<List<TransactionResponse>> getTransactionHistory(

            @AuthenticationPrincipal Jwt jwt

    ) {

        Long userId = getAuthenticatedUserId(jwt);

        List<TransactionResponse> transactions =
                transactionService.getTransactionHistory(userId);

        return ResponseEntity.ok(transactions);
    }

    // =========================================================
    // DEPOSIT API
    // =========================================================

    @PostMapping("/deposits")
    public ResponseEntity<TransactionResponse> deposit(

            @AuthenticationPrincipal Jwt jwt,

            @Valid @RequestBody DepositRequest request,

            @RequestHeader("Idempotency-Key") String idempotencyKey

    ) {

        Long userId = getAuthenticatedUserId(jwt);

        TransactionResponse response =
                transactionService.deposit(
                        userId,
                        request,
                        idempotencyKey
                );

        return ResponseEntity.ok(response);
    }

    // =========================================================
    // WITHDRAWAL API
    // =========================================================

    @PostMapping("/withdrawals")
    public ResponseEntity<TransactionResponse> withdraw(

            @AuthenticationPrincipal Jwt jwt,

            @Valid @RequestBody WithdrawalRequest request,

            @RequestHeader("Idempotency-Key") String idempotencyKey

    ) {

        Long userId = getAuthenticatedUserId(jwt);

        TransactionResponse response =
                transactionService.withdraw(
                        userId,
                        request,
                        idempotencyKey
                );

        return ResponseEntity.ok(response);
    }

    // =========================================================
    // TRANSFER API
    // =========================================================

    @PostMapping("/transfers")
    public ResponseEntity<TransactionResponse> transfer(

            @AuthenticationPrincipal Jwt jwt,

            @Valid @RequestBody TransferRequest request,

            @RequestHeader("Idempotency-Key") String idempotencyKey

    ) {

        Long userId = getAuthenticatedUserId(jwt);

        TransactionResponse response =
                transactionService.transfer(
                        userId,
                        request,
                        idempotencyKey
                );

        return ResponseEntity.ok(response);
    }

    // =========================================================
    // AUTHENTICATED USER
    // =========================================================

    private Long getAuthenticatedUserId(Jwt jwt) {

        if (jwt == null) {
            throw new IllegalStateException(
                    "Authenticated customer information is unavailable."
            );
        }

        Long userId = jwt.getClaim("userId");

        if (userId == null) {
            throw new IllegalStateException(
                    "Authenticated token does not contain a valid customer ID."
            );
        }

        return userId;
    }
}