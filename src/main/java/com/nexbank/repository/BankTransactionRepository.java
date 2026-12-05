
package com.nexbank.repository;

import com.nexbank.entity.BankTransaction;
import com.nexbank.entity.TransactionStatus;
import com.nexbank.entity.TransactionType;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface BankTransactionRepository
        extends JpaRepository<BankTransaction, Long> {

    Optional<BankTransaction> findByTransactionReference(
            String transactionReference
    );

    Optional<BankTransaction> findByInitiatedBy_IdAndIdempotencyKey(
            Long userId,
            String idempotencyKey
    );

    List<BankTransaction> findAllByInitiatedBy_IdOrderByCreatedAtDesc(
            Long userId
    );

    // Count completed transactions within a specified time window.
    long countByInitiatedBy_IdAndStatusAndCreatedAtAfter(
            Long userId,
            TransactionStatus status,
            LocalDateTime since
    );

    // Check whether the customer has previously transferred
    // money to the specified recipient.
    boolean existsByInitiatedBy_IdAndDestinationAccount_AccountNumberAndTransactionTypeAndStatus(
            Long userId,
            String destinationAccountNumber,
            TransactionType transactionType,
            TransactionStatus status
    );

    // Lock a transaction before processing an administrative release.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT tx FROM BankTransaction tx WHERE tx.id = :transactionId")
    Optional<BankTransaction> findByIdForUpdate(
            @Param("transactionId") Long transactionId
    );
}
