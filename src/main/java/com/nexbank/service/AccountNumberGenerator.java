
package com.nexbank.service;

import com.nexbank.exception.AccountNumberGenerationException;
import com.nexbank.repository.AccountRepository;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;

@Component
public class AccountNumberGenerator {

    private static final long MIN_ACCOUNT_NUMBER = 100_000_000_000L;
    private static final long MAX_ACCOUNT_NUMBER = 1_000_000_000_000L;

    private static final int MAX_ATTEMPTS = 10;

    private final AccountRepository accountRepository;
    private final SecureRandom secureRandom;

    public AccountNumberGenerator(AccountRepository accountRepository) {
        this.accountRepository = accountRepository;
        this.secureRandom = new SecureRandom();
    }

    public String generateUniqueAccountNumber() {

        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {

            long randomNumber = secureRandom.nextLong(
                    MIN_ACCOUNT_NUMBER,
                    MAX_ACCOUNT_NUMBER
            );

            String accountNumber = String.valueOf(randomNumber);

            if (!accountRepository.existsByAccountNumber(accountNumber)) {
                return accountNumber;
            }
        }

        throw new AccountNumberGenerationException();
    }
}
