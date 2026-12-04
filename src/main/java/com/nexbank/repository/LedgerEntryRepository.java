
package com.nexbank.repository;

import com.nexbank.entity.LedgerEntry;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LedgerEntryRepository
        extends JpaRepository<LedgerEntry, Long> {

    List<LedgerEntry> findAllByTransaction_IdOrderByLineNumberAsc(
            Long transactionId
    );

    List<LedgerEntry> findAllByLedgerAccount_IdOrderByCreatedAtAsc(
            Long ledgerAccountId
    );
}
