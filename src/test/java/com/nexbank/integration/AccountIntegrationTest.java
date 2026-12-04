
package com.nexbank.integration;

import com.nexbank.dto.AccountResponse;
import com.nexbank.dto.CreateAccountRequest;
import com.nexbank.entity.Account;
import com.nexbank.entity.AccountType;
import com.nexbank.entity.User;
import com.nexbank.exception.AccountNotFoundException;
import com.nexbank.exception.UserNotFoundException;
import com.nexbank.repository.AccountRepository;
import com.nexbank.repository.UserRepository;
import com.nexbank.service.AccountService;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class AccountIntegrationTest {

    @Autowired
    private AccountService accountService;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private UserRepository userRepository;

    private User createTestUser(String email) {

        User user = new User(
                "Alex Morgan",
                email,
                "test-bcrypt-hash",
                "+919876543210"
        );

        return userRepository.saveAndFlush(user);
    }

    @Test
    void openAccount_shouldPersistAccountInDatabase() {

        User user = createTestUser("account-test@example.com");

        CreateAccountRequest request =
                new CreateAccountRequest(AccountType.SAVINGS);

        AccountResponse response =
                accountService.openAccount(user.getId(), request);

        assertNotNull(response.id());
        assertTrue(response.accountNumber().matches("\\d{12}"));
        assertEquals(user.getId(), response.userId());
        assertEquals(AccountType.SAVINGS, response.accountType());
        assertEquals(new BigDecimal("0.00"), response.balance());
        assertEquals("INR", response.currency());

        Account savedAccount = accountRepository
                .findByAccountNumber(response.accountNumber())
                .orElseThrow();

        assertEquals(user.getId(), savedAccount.getUser().getId());
    }

    @Test
    void getAccountsByUserId_shouldReturnAllCustomerAccounts() {

        User user = createTestUser("multiple-accounts@example.com");

        accountService.openAccount(
                user.getId(),
                new CreateAccountRequest(AccountType.SAVINGS)
        );

        accountService.openAccount(
                user.getId(),
                new CreateAccountRequest(AccountType.CURRENT)
        );

        List<AccountResponse> accounts =
                accountService.getAccountsByUserId(user.getId());

        assertEquals(2, accounts.size());
    }

    @Test
    void getAccountByNumber_shouldReturnAccountForOwner() {

        User user = createTestUser("owner@example.com");

        AccountResponse created =
                accountService.openAccount(
                        user.getId(),
                        new CreateAccountRequest(AccountType.SAVINGS)
                );

        AccountResponse retrieved =
                accountService.getAccountByNumber(
                        user.getId(),
                        created.accountNumber()
                );

        assertEquals(created.accountNumber(), retrieved.accountNumber());
        assertEquals(user.getId(), retrieved.userId());
    }

    @Test
    void getAccountByNumber_shouldRejectDifferentCustomer() {

        User owner = createTestUser("owner-two@example.com");
        User anotherUser = createTestUser("another-user@example.com");

        AccountResponse created =
                accountService.openAccount(
                        owner.getId(),
                        new CreateAccountRequest(AccountType.SAVINGS)
                );

        assertThrows(
                AccountNotFoundException.class,
                () -> accountService.getAccountByNumber(
                        anotherUser.getId(),
                        created.accountNumber()
                )
        );
    }

    @Test
    void openAccount_shouldRejectNonexistentUser() {

        assertThrows(
                UserNotFoundException.class,
                () -> accountService.openAccount(
                        999999L,
                        new CreateAccountRequest(AccountType.SAVINGS)
                )
        );
    }
}
