
package com.nexbank.service;

import com.nexbank.entity.Account;
import com.nexbank.entity.LedgerAccount;
import com.nexbank.repository.LedgerAccountRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
@Transactional(readOnly = true)
public class LedgerAccountService {

    private final LedgerAccountRepository ledgerAccountRepository;

    public LedgerAccountService(
            LedgerAccountRepository ledgerAccountRepository
    ) {
        this.ledgerAccountRepository = ledgerAccountRepository;
    }

    @Transactional
    public LedgerAccount createCustomerLedgerAccount(Account account) {

        if (account == null || account.getId() == null) {
            throw new IllegalArgumentException(
                    "A saved bank account is required"
            );
        }

        if (ledgerAccountRepository
                .findByBankAccount_Id(account.getId())
                .isPresent()) {

            throw new IllegalStateException(
                    "A ledger account already exists for this bank account"
            );
        }

        LedgerAccount ledgerAccount =
                LedgerAccount.forCustomerAccount(account);

        return ledgerAccountRepository.save(ledgerAccount);
    }

    public LedgerAccount getCustomerLedgerAccount(Long bankAccountId) {

        return ledgerAccountRepository
                .findByBankAccount_Id(bankAccountId)
                .orElseThrow(() -> new IllegalStateException(
                        "Customer ledger account was not found"
                ));
    }

    public LedgerAccount getCashClearingAccount(String currency) {

        if (currency == null || currency.isBlank()) {
            throw new IllegalArgumentException(
                    "Currency is required"
            );
        }

        String normalizedCurrency =
                currency.trim().toUpperCase(Locale.ROOT);

        return ledgerAccountRepository
                .findByLedgerCode(
                        "CASH_CLEARING:" + normalizedCurrency
                )
                .orElseThrow(() -> new IllegalStateException(
                        "Cash-clearing ledger account was not initialized"
                ));
    }
}
