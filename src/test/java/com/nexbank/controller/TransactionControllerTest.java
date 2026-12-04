
package com.nexbank.controller;

import com.nexbank.dto.DepositRequest;
import com.nexbank.dto.WithdrawalRequest;
import com.nexbank.dto.TransferRequest;
import com.nexbank.dto.TransactionResponse;

import com.nexbank.entity.TransactionStatus;
import com.nexbank.entity.TransactionType;

import com.nexbank.service.TransactionService;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.jwt.Jwt;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TransactionControllerTest {

    @Mock
    private TransactionService transactionService;

    @InjectMocks
    private TransactionController transactionController;

    private static final Long USER_ID = 7L;

    private static final String IDEMPOTENCY_KEY =
            "controller-test-001";

    private static final String SOURCE_ACCOUNT =
            "123456789012";

    private static final String DESTINATION_ACCOUNT =
            "987654321098";

    private static final BigDecimal AMOUNT =
            new BigDecimal("100.00");

    private Jwt createJwt() {

        Instant now = Instant.now();

        return Jwt.withTokenValue("test-token")
                .header("alg", "HS256")
                .claim("userId", USER_ID)
                .issuedAt(now)
                .expiresAt(now.plusSeconds(900))
                .build();
    }

    private TransactionResponse createResponse(
            TransactionType type,
            String source,
            String destination
    ) {

        return new TransactionResponse(
                1L,
                UUID.randomUUID().toString(),
                type,
                TransactionStatus.COMPLETED,
                AMOUNT,
                "INR",
                source,
                destination,
                "Controller test",
                LocalDateTime.now(),
                LocalDateTime.now()
        );
    }

    @Test
    void depositShouldCallTransactionServiceWithAuthenticatedUser() {

        Jwt jwt = createJwt();

        DepositRequest request = new DepositRequest(
                DESTINATION_ACCOUNT,
                AMOUNT,
                "Controller deposit test"
        );

        TransactionResponse expectedResponse = createResponse(
                TransactionType.DEPOSIT,
                null,
                DESTINATION_ACCOUNT
        );

        when(transactionService.deposit(
                USER_ID,
                request,
                IDEMPOTENCY_KEY
        )).thenReturn(expectedResponse);

        ResponseEntity<TransactionResponse> response =
                transactionController.deposit(
                        jwt,
                        request,
                        IDEMPOTENCY_KEY
                );

        assertEquals(HttpStatus.OK, response.getStatusCode());

        assertEquals(
                TransactionType.DEPOSIT,
                response.getBody().transactionType()
        );

        assertEquals(
                TransactionStatus.COMPLETED,
                response.getBody().status()
        );

        verify(transactionService).deposit(
                USER_ID,
                request,
                IDEMPOTENCY_KEY
        );
    }

    @Test
    void withdrawalShouldCallTransactionServiceWithAuthenticatedUser() {

        Jwt jwt = createJwt();

        WithdrawalRequest request = new WithdrawalRequest(
                SOURCE_ACCOUNT,
                AMOUNT,
                "Controller withdrawal test"
        );

        TransactionResponse expectedResponse = createResponse(
                TransactionType.WITHDRAWAL,
                SOURCE_ACCOUNT,
                null
        );

        when(transactionService.withdraw(
                USER_ID,
                request,
                IDEMPOTENCY_KEY
        )).thenReturn(expectedResponse);

        ResponseEntity<TransactionResponse> response =
                transactionController.withdraw(
                        jwt,
                        request,
                        IDEMPOTENCY_KEY
                );

        assertEquals(HttpStatus.OK, response.getStatusCode());

        assertEquals(
                TransactionType.WITHDRAWAL,
                response.getBody().transactionType()
        );

        verify(transactionService).withdraw(
                USER_ID,
                request,
                IDEMPOTENCY_KEY
        );
    }

    @Test
    void transferShouldCallTransactionServiceWithAuthenticatedUser() {

        Jwt jwt = createJwt();

        TransferRequest request = new TransferRequest(
                SOURCE_ACCOUNT,
                DESTINATION_ACCOUNT,
                AMOUNT,
                "Controller transfer test"
        );

        TransactionResponse expectedResponse = createResponse(
                TransactionType.TRANSFER,
                SOURCE_ACCOUNT,
                DESTINATION_ACCOUNT
        );

        when(transactionService.transfer(
                USER_ID,
                request,
                IDEMPOTENCY_KEY
        )).thenReturn(expectedResponse);

        ResponseEntity<TransactionResponse> response =
                transactionController.transfer(
                        jwt,
                        request,
                        IDEMPOTENCY_KEY
                );

        assertEquals(HttpStatus.OK, response.getStatusCode());

        assertEquals(
                TransactionType.TRANSFER,
                response.getBody().transactionType()
        );

        verify(transactionService).transfer(
                USER_ID,
                request,
                IDEMPOTENCY_KEY
        );
    }

    @Test
    void missingJwtShouldRejectTransactionRequest() {

        DepositRequest request = new DepositRequest(
                DESTINATION_ACCOUNT,
                AMOUNT,
                "Missing JWT test"
        );

        assertThrows(
                IllegalStateException.class,
                () -> transactionController.deposit(
                        null,
                        request,
                        IDEMPOTENCY_KEY
                )
        );

        verifyNoInteractions(transactionService);
    }
}
