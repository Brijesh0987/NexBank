
package com.nexbank.integration;

import com.nexbank.dto.DepositRequest;
import com.nexbank.dto.TransactionResponse;
import com.nexbank.dto.WithdrawalRequest;
import com.nexbank.entity.*;
import com.nexbank.exception.InsufficientFundsException;
import com.nexbank.repository.*;
import com.nexbank.service.LedgerAccountService;
import com.nexbank.service.TransactionService;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class TransactionServiceWithdrawalIntegrationTest {

    @Autowired
    private TransactionService transactionService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private BankTransactionRepository bankTransactionRepository;

    @Autowired
    private LedgerEntryRepository ledgerEntryRepository;

    @Autowired
    private LedgerAccountRepository ledgerAccountRepository;

    @Autowired
    private LedgerAccountService ledgerAccountService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private Long testUserId;
    private Long testAccountId;
    private String testAccountNumber;

    private static final BigDecimal DEPOSIT_AMOUNT =
            new BigDecimal("1250.50");

    private static final BigDecimal WITHDRAWAL_AMOUNT =
            new BigDecimal("500.00");

    private record TestAccount(
            Long userId,
            Long accountId,
            String accountNumber
    ) {
    }

    @BeforeEach
    void setUp() {

        TestAccount testAccount =
                new TransactionTemplate(transactionManager).execute(status -> {

                    String email = "withdrawal-"
                            + UUID.randomUUID()
                            + "@example.com";

                    String accountNumber = Long.toString(
                            ThreadLocalRandom.current().nextLong(
                                    100_000_000_000L,
                                    1_000_000_000_000L
                            )
                    );

                    User user = new User(
                            "Withdrawal Integration Customer",
                            email,
                            "TestPasswordHash123!",
                            "+919876543210"
                    );

                    User savedUser = userRepository.save(user);

                    Account account = new Account(
                            accountNumber,
                            savedUser,
                            AccountType.SAVINGS
                    );

                    Account savedAccount =
                            accountRepository.save(account);

                    ledgerAccountService.createCustomerLedgerAccount(
                            savedAccount
                    );

                    return new TestAccount(
                            savedUser.getId(),
                            savedAccount.getId(),
                            savedAccount.getAccountNumber()
                    );
                });

        assertNotNull(testAccount);

        testUserId = testAccount.userId();
        testAccountId = testAccount.accountId();
        testAccountNumber = testAccount.accountNumber();
    }

    @AfterEach
    void cleanUp() {

        if (testUserId == null) {
            return;
        }

        new TransactionTemplate(transactionManager)
                .executeWithoutResult(status -> {

                    // Delete ledger entries before their transactions.
                    List<BankTransaction> transactions =
                            bankTransactionRepository
                                    .findAllByInitiatedBy_IdOrderByCreatedAtDesc(
                                            testUserId
                                    );

                    for (BankTransaction transaction : transactions) {

                        List<LedgerEntry> entries =
                                ledgerEntryRepository
                                        .findAllByTransaction_IdOrderByLineNumberAsc(
                                                transaction.getId()
                                        );

                        ledgerEntryRepository.deleteAll(entries);
                    }

                    bankTransactionRepository.deleteAll(transactions);

                    // Delete the customer ledger account before
                    // deleting its associated bank account.
                    ledgerAccountRepository
                            .findByBankAccount_Id(testAccountId)
                            .ifPresent(ledgerAccountRepository::delete);

                    accountRepository.deleteById(testAccountId);

                    userRepository.deleteById(testUserId);
                });
    }

    @Test
    void successfulWithdrawalShouldUpdateBalanceAndPersistLedgerEntries() {

        // First deposit money into the account.
        DepositRequest depositRequest = new DepositRequest(
                testAccountNumber,
                DEPOSIT_AMOUNT,
                "Initial funding"
        );

        transactionService.deposit(
                testUserId,
                depositRequest,
                "it-deposit-" + UUID.randomUUID()
        );

        // Now withdraw part of the deposited amount.
        WithdrawalRequest withdrawalRequest = new WithdrawalRequest(
                testAccountNumber,
                WITHDRAWAL_AMOUNT,
                "Integration test withdrawal"
        );

        TransactionResponse response = transactionService.withdraw(
                testUserId,
                withdrawalRequest,
                "it-withdraw-" + UUID.randomUUID()
        );

        assertEquals(
                TransactionType.WITHDRAWAL,
                response.transactionType()
        );

        assertEquals(
                TransactionStatus.COMPLETED,
                response.status()
        );

        // The expected remaining balance is ₹750.50.
        BigDecimal expectedBalance =
                new BigDecimal("750.50");

        Account persistedAccount = accountRepository
                .findByAccountNumber(testAccountNumber)
                .orElseThrow();

        assertEquals(
                0,
                expectedBalance.compareTo(persistedAccount.getBalance())
        );

        BankTransaction transaction =
                bankTransactionRepository
                        .findByTransactionReference(
                                response.transactionReference()
                        )
                        .orElseThrow();

        List<LedgerEntry> entries =
                ledgerEntryRepository
                        .findAllByTransaction_IdOrderByLineNumberAsc(
                                transaction.getId()
                        );

        assertEquals(2, entries.size());

        // Withdrawal: Debit customer deposit, credit cash clearing.
        assertEquals(LedgerSide.DEBIT, entries.get(0).getSide());
        assertEquals(LedgerSide.CREDIT, entries.get(1).getSide());

        assertEquals(
                0,
                WITHDRAWAL_AMOUNT.compareTo(entries.get(0).getAmount())
        );

        assertEquals(
                0,
                WITHDRAWAL_AMOUNT.compareTo(entries.get(1).getAmount())
        );

        BigDecimal totalDebits = entries.stream()
                .filter(entry -> entry.getSide() == LedgerSide.DEBIT)
                .map(LedgerEntry::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal totalCredits = entries.stream()
                .filter(entry -> entry.getSide() == LedgerSide.CREDIT)
                .map(LedgerEntry::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        assertEquals(0, totalDebits.compareTo(totalCredits));
    }

    @Test
    void insufficientFundsShouldRollbackTransactionAndPreserveBalance() {

        WithdrawalRequest request = new WithdrawalRequest(
                testAccountNumber,
                WITHDRAWAL_AMOUNT,
                "Insufficient funds test"
        );

        assertThrows(
                InsufficientFundsException.class,
                () -> transactionService.withdraw(
                        testUserId,
                        request,
                        "it-insufficient-" + UUID.randomUUID()
                )
        );

        // Read after the failed service transaction has rolled back.
        Account persistedAccount = accountRepository
                .findByAccountNumber(testAccountNumber)
                .orElseThrow();

        assertEquals(
                0,
                BigDecimal.ZERO.compareTo(persistedAccount.getBalance())
        );

        // The pending transaction must also have been rolled back.
        List<BankTransaction> transactions =
                bankTransactionRepository
                        .findAllByInitiatedBy_IdOrderByCreatedAtDesc(
                                testUserId
                        );

        assertTrue(transactions.isEmpty());
    }

    @Test
    void duplicateWithdrawalShouldNotDeductMoneyTwice() {

        DepositRequest depositRequest = new DepositRequest(
                testAccountNumber,
                new BigDecimal("1000.00"),
                "Initial funding"
        );

        transactionService.deposit(
                testUserId,
                depositRequest,
                "it-fund-" + UUID.randomUUID()
        );

        WithdrawalRequest request = new WithdrawalRequest(
                testAccountNumber,
                new BigDecimal("400.00"),
                "Duplicate withdrawal test"
        );

        String idempotencyKey =
                "it-duplicate-" + UUID.randomUUID();

        TransactionResponse firstResponse =
                transactionService.withdraw(
                        testUserId,
                        request,
                        idempotencyKey
                );

        TransactionResponse secondResponse =
                transactionService.withdraw(
                        testUserId,
                        request,
                        idempotencyKey
                );

        // Both responses must refer to the same transaction.
        assertEquals(
                firstResponse.transactionReference(),
                secondResponse.transactionReference()
        );

        Account persistedAccount = accountRepository
                .findByAccountNumber(testAccountNumber)
                .orElseThrow();

        // ₹1,000 - ₹400 = ₹600, not ₹200.
        assertEquals(
                0,
                new BigDecimal("600.00")
                        .compareTo(persistedAccount.getBalance())
        );

        BankTransaction withdrawal =
                bankTransactionRepository
                        .findByTransactionReference(
                                firstResponse.transactionReference()
                        )
                        .orElseThrow();

        List<LedgerEntry> entries =
                ledgerEntryRepository
                        .findAllByTransaction_IdOrderByLineNumberAsc(
                                withdrawal.getId()
                        );

        assertEquals(2, entries.size());
    }
}
