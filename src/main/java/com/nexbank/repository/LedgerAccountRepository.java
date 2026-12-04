
package com.nexbank.repository;

import com.nexbank.entity.LedgerAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface LedgerAccountRepository
        extends JpaRepository<LedgerAccount, Long> {

    Optional<LedgerAccount> findByLedgerCode(String ledgerCode);

    Optional<LedgerAccount> findByBankAccount_Id(Long bankAccountId);

    boolean existsByLedgerCode(String ledgerCode);
}
