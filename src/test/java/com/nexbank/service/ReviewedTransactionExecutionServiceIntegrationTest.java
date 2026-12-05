
package com.nexbank.service;

import com.nexbank.entity.Account;
import com.nexbank.entity.AccountType;
import com.nexbank.entity.BankTransaction;
import com.nexbank.entity.LedgerAccount;
import com.nexbank.entity.LedgerEntry;
import com.nexbank.entity.TransactionStatus;
import com.nexbank.entity.TransactionType;
import com.nexbank.entity.User;
import com.nexbank.entity.UserRole;

import com.nexbank.exception.InsufficientFundsException;

import com.nexbank.repository.AccountRepository;
import com.nexbank.repository.BankTransactionRepository;
import com.nexbank.repository.LedgerAccountRepository;
import com.nexbank.repository.LedgerEntryRepository;
import com.nexbank.repository.UserRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class ReviewedTransactionExecutionServiceIntegrationTest {

    @Autowired
    private ReviewedTransactionExecutionService executionService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private BankTransactionRepository bankTransactionRepository;

    @Autowired
    private LedgerAccountRepository ledgerAccountRepository;

    @Autowired
    private LedgerEntryRepository ledgerEntryRepository;

    @Autowired
    private LedgerAccountService ledgerAccountService;

    private User sender;
    private User recipient;

    private Account senderAccount;
    private Account recipientAccount;

    @BeforeEach
    void setUp() {

        sender = userRepository.saveAndFlush(
                new User(
                        "Test Sender",
                        "sender@example.com",
                        "test-password-hash",
                        "9876543210",
                        UserRole.CUSTOMER
                )
        );

        recipient = userRepository.saveAndFlush(
                new User(
                        "Test Recipient",
                        "recipient@example.com",
                        "test-password-hash",
                        "9876543211",
                        UserRole.CUSTOMER
                )
        );

        senderAccount = accountRepository.saveAndFlush(
                new Account(
                        "100000000001",
                        sender,
                        AccountType.SAVINGS
                )
        );

        recipientAccount = accountRepository.saveAndFlush(
                new Account(
                        "100000000002",
                        recipient,
                        AccountType.SAVINGS
                )
        );

        // Create customer ledger accounts.
        ledgerAccountService.createCustomerLedgerAccount(senderAccount);
        ledgerAccountService.createCustomerLedgerAccount(recipientAccount);

        // Ensure the INR cash-clearing account exists.
        if (ledgerAccountRepository
                .findByLedgerCode("CASH_CLEARING:INR")
                .isEmpty()) {

            ledgerAccountRepository.saveAndFlush(
                    LedgerAccount.cashClearing("INR")
            );
        }

        // Seed the sender account with an opening test balance.
        senderAccount.credit(new BigDecimal("500.00"));

        accountRepository.flush();
    }

    // ----------------------------------------------------
    // HELPER: CREATE A REVIEW-REQUIRED TRANSACTION
    // ----------------------------------------------------

    private BankTransaction createReviewedTransaction(
            User initiator,
            TransactionType type,
            BigDecimal amount,
            Account source,
            Account destination
    ) {

        BankTransaction transaction = new BankTransaction(
                UUID.randomUUID().toString(),
                UUID.randomUUID().toString(),
                "a".repeat(64),
                initiator,
                type,
                amount,
                "INR",
                source,
                destination,
                "Integration test reviewed transaction"
        );

        transaction.markReviewRequired();

        return bankTransactionRepository.saveAndFlush(transaction);
    }

    // ----------------------------------------------------
    // HELPER: VERIFY TWO BALANCED LEDGER ENTRIES
    // ----------------------------------------------------

    private void assertBalancedLedger(
            BankTransaction transaction,
            BigDecimal expectedAmount
    ) {

        List<LedgerEntry> entries =
                ledgerEntryRepository
                        .findAllByTransaction_IdOrderByLineNumberAsc(
                                transaction.getId()
                        );

        assertEquals(
                2,
                entries.size(),
                "A completed transaction must contain two ledger entries."
        );

        assertEquals(
                0,
                entries.get(0).getAmount().compareTo(expectedAmount)
        );

        assertEquals(
                0,
                entries.get(1).getAmount().compareTo(expectedAmount)
        );

        assertNotEquals(
                entries.get(0).getSide(),
                entries.get(1).getSide(),
                "The ledger must contain one debit and one credit."
        );
    }

    // ----------------------------------------------------
    // DEPOSIT TEST
    // ----------------------------------------------------

    @Test
    void reviewedDepositShouldCreditDestinationAndCreateLedgerEntries() {

        BigDecimal amount = new BigDecimal("125.00");

        BankTransaction transaction = createReviewedTransaction(
                recipient,
                TransactionType.DEPOSIT,
                amount,
                null,
                recipientAccount
        );

        BankTransaction result =
                executionService.executeAfterReview(transaction.getId());

        assertEquals(
                TransactionStatus.COMPLETED,
                result.getStatus()
        );

        assertEquals(
                0,
                recipientAccount.getBalance().compareTo(amount)
        );

        assertBalancedLedger(transaction, amount);

        assertNotNull(result.getCompletedAt());
    }

    // ----------------------------------------------------
    // WITHDRAWAL TEST
    // ----------------------------------------------------

    @Test
    void reviewedWithdrawalShouldDebitSourceAndCreateLedgerEntries() {

        BigDecimal amount = new BigDecimal("75.00");

        BankTransaction transaction = createReviewedTransaction(
                sender,
                TransactionType.WITHDRAWAL,
                amount,
                senderAccount,
                null
        );

        BankTransaction result =
                executionService.executeAfterReview(transaction.getId());

        assertEquals(
                TransactionStatus.COMPLETED,
                result.getStatus()
        );

        assertEquals(
                0,
                senderAccount.getBalance()
                        .compareTo(new BigDecimal("425.00"))
        );

        assertBalancedLedger(transaction, amount);

        assertNotNull(result.getCompletedAt());
    }

    // ----------------------------------------------------
    // TRANSFER TEST
    // ----------------------------------------------------

    @Test
    void reviewedTransferShouldUpdateBothAccountsAndCreateLedgerEntries() {

        BigDecimal amount = new BigDecimal("125.00");

        BankTransaction transaction = createReviewedTransaction(
                sender,
                TransactionType.TRANSFER,
                amount,
                senderAccount,
                recipientAccount
        );

        BankTransaction result =
                executionService.executeAfterReview(transaction.getId());

        assertEquals(
                TransactionStatus.COMPLETED,
                result.getStatus()
        );

        assertEquals(
                0,
                senderAccount.getBalance()
                        .compareTo(new BigDecimal("375.00"))
        );

        assertEquals(
                0,
                recipientAccount.getBalance()
                        .compareTo(new BigDecimal("125.00"))
        );

        assertBalancedLedger(transaction, amount);

        assertNotNull(result.getCompletedAt());
    }

    // ----------------------------------------------------
    // INSUFFICIENT FUNDS TEST
    // ----------------------------------------------------

    @Test
    void reviewedWithdrawalWithInsufficientFundsShouldNotMoveMoney() {

        BigDecimal amount = new BigDecimal("600.00");

        BankTransaction transaction = createReviewedTransaction(
                sender,
                TransactionType.WITHDRAWAL,
                amount,
                senderAccount,
                null
        );

        assertThrows(
                InsufficientFundsException.class,
                () -> executionService.executeAfterReview(
                        transaction.getId()
                )
        );

        assertEquals(
                0,
                senderAccount.getBalance()
                        .compareTo(new BigDecimal("500.00"))
        );

        assertEquals(
                TransactionStatus.REVIEW_REQUIRED,
                transaction.getStatus()
        );

        assertTrue(
                ledgerEntryRepository
                        .findAllByTransaction_IdOrderByLineNumberAsc(
                                transaction.getId()
                        )
                        .isEmpty()
        );
    }

    // ----------------------------------------------------
    // DUPLICATE EXECUTION TEST
    // ----------------------------------------------------

    @Test
    void completedTransactionMustNotBeExecutedAgain() {

        BigDecimal amount = new BigDecimal("100.00");

        BankTransaction transaction = createReviewedTransaction(
                sender,
                TransactionType.TRANSFER,
                amount,
                senderAccount,
                recipientAccount
        );

        executionService.executeAfterReview(transaction.getId());

        BigDecimal senderBalanceAfterFirstExecution =
                senderAccount.getBalance();

        BigDecimal recipientBalanceAfterFirstExecution =
                recipientAccount.getBalance();

        assertThrows(
                IllegalStateException.class,
                () -> executionService.executeAfterReview(
                        transaction.getId()
                )
        );

        assertEquals(
                0,
                senderAccount.getBalance()
                        .compareTo(senderBalanceAfterFirstExecution)
        );

        assertEquals(
                0,
                recipientAccount.getBalance()
                        .compareTo(recipientBalanceAfterFirstExecution)
        );

        assertEquals(
                TransactionStatus.COMPLETED,
                transaction.getStatus()
        );

        assertBalancedLedger(transaction, amount);
    }
}
