
package com.nexbank.service;

import com.nexbank.dto.AccountResponse;
import com.nexbank.dto.CreateAccountRequest;
import com.nexbank.entity.Account;
import com.nexbank.entity.AccountStatus;
import com.nexbank.entity.AccountType;
import com.nexbank.entity.User;
import com.nexbank.exception.AccountNotFoundException;
import com.nexbank.exception.UserNotFoundException;
import com.nexbank.repository.AccountRepository;
import com.nexbank.repository.UserRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.mockito.Mockito.mock;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AccountServiceTest {

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private AccountNumberGenerator accountNumberGenerator;

    private AccountService accountService;

    @BeforeEach
    void setUp() {
        accountService = new AccountService(
                accountRepository,
                userRepository,
                accountNumberGenerator,
                mock(LedgerAccountService.class)
        );
    }

    @Test
    void openAccount_shouldCreateSavingsAccount() {

        Long userId = 1L;

        User user = new User(
                "Alex Morgan",
                "alex@example.com",
                "hashed-password",
                "+919876543210"
        );

        when(userRepository.findById(userId))
                .thenReturn(Optional.of(user));

        when(accountNumberGenerator.generateUniqueAccountNumber())
                .thenReturn("123456789012");

        when(accountRepository.save(any(Account.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        AccountResponse response = accountService.openAccount(
                userId,
                new CreateAccountRequest(AccountType.SAVINGS)
        );

        ArgumentCaptor<Account> captor =
                ArgumentCaptor.forClass(Account.class);

        verify(accountRepository).save(captor.capture());

        Account savedAccount = captor.getValue();

        assertEquals("123456789012", response.accountNumber());
        assertEquals(AccountType.SAVINGS, response.accountType());
        assertEquals(AccountStatus.ACTIVE, response.status());
        assertEquals(new BigDecimal("0.00"), response.balance());
        assertEquals("INR", response.currency());

        assertSame(user, savedAccount.getUser());

        verify(accountNumberGenerator).generateUniqueAccountNumber();
    }

    @Test
    void openAccount_shouldRejectUnknownUser() {

        when(userRepository.findById(99L))
                .thenReturn(Optional.empty());

        assertThrows(
                UserNotFoundException.class,
                () -> accountService.openAccount(
                        99L,
                        new CreateAccountRequest(AccountType.SAVINGS)
                )
        );

        verify(accountRepository, never()).save(any(Account.class));

        verify(accountNumberGenerator, never())
                .generateUniqueAccountNumber();
    }

    @Test
    void getAccountsByUserId_shouldReturnCustomerAccounts() {

        Long userId = 1L;

        User user = new User(
                "Alex Morgan",
                "alex@example.com",
                "hashed-password",
                "+919876543210"
        );

        Account account = new Account(
                "123456789012",
                user,
                AccountType.SAVINGS
        );

        when(userRepository.existsById(userId))
                .thenReturn(true);

        when(accountRepository.findAllByUser_Id(userId))
                .thenReturn(List.of(account));

        List<AccountResponse> responses =
                accountService.getAccountsByUserId(userId);

        assertEquals(1, responses.size());
        assertEquals("123456789012", responses.get(0).accountNumber());
        assertEquals(AccountType.SAVINGS, responses.get(0).accountType());

        verify(accountRepository).findAllByUser_Id(userId);
    }

    @Test
    void getAccountsByUserId_shouldRejectUnknownUser() {

        when(userRepository.existsById(99L))
                .thenReturn(false);

        assertThrows(
                UserNotFoundException.class,
                () -> accountService.getAccountsByUserId(99L)
        );

        verify(accountRepository, never()).findAllByUser_Id(any());
    }

    @Test
    void getAccountByNumber_shouldRejectAnotherCustomersAccount() {

        User accountOwner = mock(User.class);

        when(accountOwner.getId()).thenReturn(1L);

        Account account = new Account(
                "123456789012",
                accountOwner,
                AccountType.SAVINGS
        );

        when(accountRepository.findByAccountNumber("123456789012"))
                .thenReturn(Optional.of(account));

        assertThrows(
                AccountNotFoundException.class,
                () -> accountService.getAccountByNumber(
                        2L,
                        "123456789012"
                )
        );
    }
}
