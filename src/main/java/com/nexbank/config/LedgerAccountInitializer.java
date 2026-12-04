
package com.nexbank.config;

import com.nexbank.entity.LedgerAccount;
import com.nexbank.repository.LedgerAccountRepository;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class LedgerAccountInitializer {

    @Bean
    ApplicationRunner initializeCashClearingAccount(
            LedgerAccountRepository ledgerAccountRepository
    ) {
        return args -> {

            String ledgerCode = "CASH_CLEARING:INR";

            if (!ledgerAccountRepository.existsByLedgerCode(ledgerCode)) {

                LedgerAccount cashClearingAccount =
                        LedgerAccount.cashClearing("INR");

                ledgerAccountRepository.save(cashClearingAccount);
            }
        };
    }
}
