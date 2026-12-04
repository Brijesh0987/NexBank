
package com.nexbank.dto;

import com.nexbank.entity.BankTransaction;
import com.nexbank.entity.TransactionStatus;
import com.nexbank.entity.TransactionType;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record TransactionResponse(

        Long id,
        String transactionReference,
        TransactionType transactionType,
        TransactionStatus status,
        BigDecimal amount,
        String currency,
        String sourceAccountNumber,
        String destinationAccountNumber,
        String description,
        LocalDateTime createdAt,
        LocalDateTime completedAt

) {

    public static TransactionResponse from(BankTransaction transaction) {

        String sourceAccountNumber =
                transaction.getSourceAccount() == null
                        ? null
                        : transaction.getSourceAccount().getAccountNumber();

        String destinationAccountNumber =
                transaction.getDestinationAccount() == null
                        ? null
                        : transaction.getDestinationAccount().getAccountNumber();

        return new TransactionResponse(
                transaction.getId(),
                transaction.getTransactionReference(),
                transaction.getTransactionType(),
                transaction.getStatus(),
                transaction.getAmount(),
                transaction.getCurrency(),
                sourceAccountNumber,
                destinationAccountNumber,
                transaction.getDescription(),
                transaction.getCreatedAt(),
                transaction.getCompletedAt()
        );
    }
}
