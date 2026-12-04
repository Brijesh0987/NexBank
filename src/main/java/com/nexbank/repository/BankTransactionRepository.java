
package com.nexbank.repository;

import com.nexbank.entity.BankTransaction;
import org.springframework.data.jpa.repository.JpaRepository;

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
}
