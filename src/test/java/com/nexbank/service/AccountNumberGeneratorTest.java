
package com.nexbank.service;

import com.nexbank.exception.AccountNumberGenerationException;
import com.nexbank.repository.AccountRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AccountNumberGeneratorTest {

    @Mock
    private AccountRepository accountRepository;

    private AccountNumberGenerator accountNumberGenerator;

    @BeforeEach
    void setUp() {
        accountNumberGenerator =
                new AccountNumberGenerator(accountRepository);
    }

    @Test
    void generateUniqueAccountNumber_shouldGenerate12Digits() {

        when(accountRepository.existsByAccountNumber(anyString()))
                .thenReturn(false);

        String accountNumber =
                accountNumberGenerator.generateUniqueAccountNumber();

        assertNotNull(accountNumber);
        assertTrue(accountNumber.matches("\\d{12}"));

        verify(accountRepository, times(1))
                .existsByAccountNumber(accountNumber);
    }

    @Test
    void generateUniqueAccountNumber_shouldRetryOnDuplicate() {

        when(accountRepository.existsByAccountNumber(anyString()))
                .thenReturn(true, false);

        String accountNumber =
                accountNumberGenerator.generateUniqueAccountNumber();

        assertNotNull(accountNumber);
        assertTrue(accountNumber.matches("\\d{12}"));

        verify(accountRepository, times(2))
                .existsByAccountNumber(anyString());
    }

    @Test
    void generateUniqueAccountNumber_shouldFailAfterMaximumAttempts() {

        when(accountRepository.existsByAccountNumber(anyString()))
                .thenReturn(true);

        assertThrows(
                AccountNumberGenerationException.class,
                () -> accountNumberGenerator.generateUniqueAccountNumber()
        );

        verify(accountRepository, times(10))
                .existsByAccountNumber(anyString());
    }
}
