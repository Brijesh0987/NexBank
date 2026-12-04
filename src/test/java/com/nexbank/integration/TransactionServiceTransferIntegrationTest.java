
package com.nexbank.integration;

import com.nexbank.dto.DepositRequest;
import com.nexbank.dto.TransferRequest;
import com.nexbank.dto.TransactionResponse;

import com.nexbank.entity.Account;
import com.nexbank.entity.AccountType;
import com.nexbank.entity.BankTransaction;
import com.nexbank.entity.LedgerEntry;
import com.nexbank.entity.LedgerSide;
import com.nexbank.entity.TransactionStatus;
import com.nexbank.entity.TransactionType;
import com.nexbank.entity.User;

import com.nexbank.exception.AccountNotFoundException;
import com.nexbank.exception.InsufficientFundsException;

import com.nexbank.repository.AccountRepository;
import com.nexbank.repository.BankTransactionRepository;
import com.nexbank.repository.LedgerAccountRepository;
import com.nexbank.repository.LedgerEntryRepository;
import com.nexbank.repository.UserRepository;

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
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class TransactionServiceTransferIntegrationTest {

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

    private Long senderUserId;
    private Long recipientUserId;

    private Long senderAccountId;
    private Long recipientAccountId;

    private String senderAccountNumber;
    private String recipientAccountNumber;

    private record TestFixture(
            Long senderUserId,
            Long recipientUserId,
            Long senderAccountId,
            Long recipientAccountId,
            String senderAccountNumber,
            String recipientAccountNumber
    ) {
    }

    @BeforeEach
    void setUp() {

        TestFixture fixture =
                new TransactionTemplate(transactionManager)
                        .execute(status -> {

                            String senderEmail =
                                    "transfer-sender-"
                                            + UUID.randomUUID()
                                            + "@example.com";

                            String recipientEmail =
                                    "transfer-recipient-"
                                            + UUID.randomUUID()
                                            + "@example.com";

                            String senderNumber =
                                    generateAccountNumber();

                            String recipientNumber =
                                    generateAccountNumber();

                            User sender = new User(
                                    "Transfer Sender",
                                    senderEmail,
                                    "TestPasswordHash123!",
                                    "+919876543210"
                            );

                            User recipient = new User(
                                    "Transfer Recipient",
                                    recipientEmail,
                                    "TestPasswordHash123!",
                                    "+919876543211"
                            );

                            User savedSender =
                                    userRepository.save(sender);

                            User savedRecipient =
                                    userRepository.save(recipient);

                            Account senderAccount = new Account(
                                    senderNumber,
                                    savedSender,
                                    AccountType.SAVINGS
                            );

                            Account recipientAccount = new Account(
                                    recipientNumber,
                                    savedRecipient,
                                    AccountType.SAVINGS
                            );

                            Account savedSenderAccount =
                                    accountRepository.save(senderAccount);

                            Account savedRecipientAccount =
                                    accountRepository.save(recipientAccount);

                            // Give both bank accounts their own
                            // customer ledger accounts.
                            ledgerAccountService
                                    .createCustomerLedgerAccount(
                                            savedSenderAccount
                                    );

                            ledgerAccountService
                                    .createCustomerLedgerAccount(
                                            savedRecipientAccount
                                    );

                            return new TestFixture(
                                    savedSender.getId(),
                                    savedRecipient.getId(),
                                    savedSenderAccount.getId(),
                                    savedRecipientAccount.getId(),
                                    senderNumber,
                                    recipientNumber
                            );
                        });

        assertNotNull(fixture);

        senderUserId = fixture.senderUserId();
        recipientUserId = fixture.recipientUserId();

        senderAccountId = fixture.senderAccountId();
        recipientAccountId = fixture.recipientAccountId();

        senderAccountNumber = fixture.senderAccountNumber();
        recipientAccountNumber = fixture.recipientAccountNumber();
    }

    private String generateAccountNumber() {

        return Long.toString(
                ThreadLocalRandom.current().nextLong(
                        100_000_000_000L,
                        999_999_999_999L
                )
        );
    }

    private void fundSender(BigDecimal amount) {

        DepositRequest depositRequest = new DepositRequest(
                senderAccountNumber,
                amount,
                "Initial transfer funding"
        );

        transactionService.deposit(
                senderUserId,
                depositRequest,
                "transfer-fund-" + UUID.randomUUID()
        );
    }

    @AfterEach
    void cleanUp() {

        if (senderUserId == null) {
            return;
        }

        new TransactionTemplate(transactionManager)
                .executeWithoutResult(status -> {

                    // Collect transactions initiated by both test users.
                    List<BankTransaction> transactions =
                            new ArrayList<>();

                    transactions.addAll(
                            bankTransactionRepository
                                    .findAllByInitiatedBy_IdOrderByCreatedAtDesc(
                                            senderUserId
                                    )
                    );

                    transactions.addAll(
                            bankTransactionRepository
                                    .findAllByInitiatedBy_IdOrderByCreatedAtDesc(
                                            recipientUserId
                                    )
                    );

                    // Delete ledger entries before transactions.
                    for (BankTransaction transaction : transactions) {

                        List<LedgerEntry> entries =
                                ledgerEntryRepository
                                        .findAllByTransaction_IdOrderByLineNumberAsc(
                                                transaction.getId()
                                        );

                        ledgerEntryRepository.deleteAll(entries);
                    }

                    bankTransactionRepository.deleteAll(transactions);

                    // Delete customer ledger accounts before bank accounts.
                    ledgerAccountRepository
                            .findByBankAccount_Id(senderAccountId)
                            .ifPresent(ledgerAccountRepository::delete);

                    ledgerAccountRepository
                            .findByBankAccount_Id(recipientAccountId)
                            .ifPresent(ledgerAccountRepository::delete);

                    accountRepository.deleteById(senderAccountId);
                    accountRepository.deleteById(recipientAccountId);

                    userRepository.deleteById(senderUserId);
                    userRepository.deleteById(recipientUserId);
                });
    }

    // =========================================================
    // TEST 1: SUCCESSFUL TRANSFER
    // =========================================================

    @Test
    void successfulTransferShouldUpdateBothBalancesAndLedgerEntries() {

        // Give the sender ₹1,200.50.
        fundSender(new BigDecimal("1200.50"));

        TransferRequest request = new TransferRequest(
                senderAccountNumber,
                recipientAccountNumber,
                new BigDecimal("500.00"),
                "Successful integration transfer"
        );

        TransactionResponse response = transactionService.transfer(
                senderUserId,
                request,
                "it-transfer-" + UUID.randomUUID()
        );

        assertEquals(
                TransactionType.TRANSFER,
                response.transactionType()
        );

        assertEquals(
                TransactionStatus.COMPLETED,
                response.status()
        );

        // Verify sender and recipient balances from the database.
        Account sender = accountRepository
                .findByAccountNumber(senderAccountNumber)
                .orElseThrow();

        Account recipient = accountRepository
                .findByAccountNumber(recipientAccountNumber)
                .orElseThrow();

        assertEquals(
                0,
                new BigDecimal("700.50")
                        .compareTo(sender.getBalance())
        );

        assertEquals(
                0,
                new BigDecimal("500.00")
                        .compareTo(recipient.getBalance())
        );

        // Retrieve the persisted transfer transaction.
        BankTransaction transaction =
                bankTransactionRepository
                        .findByTransactionReference(
                                response.transactionReference()
                        )
                        .orElseThrow();

        assertEquals(
                TransactionType.TRANSFER,
                transaction.getTransactionType()
        );

        // Verify the two ledger entries.
        List<LedgerEntry> entries =
                ledgerEntryRepository
                        .findAllByTransaction_IdOrderByLineNumberAsc(
                                transaction.getId()
                        );

        assertEquals(2, entries.size());

        assertEquals(
                LedgerSide.DEBIT,
                entries.get(0).getSide()
        );

        assertEquals(
                LedgerSide.CREDIT,
                entries.get(1).getSide()
        );

        assertEquals(
                0,
                new BigDecimal("500.00")
                        .compareTo(entries.get(0).getAmount())
        );

        assertEquals(
                0,
                new BigDecimal("500.00")
                        .compareTo(entries.get(1).getAmount())
        );

        // Verify that total debits equal total credits.
        BigDecimal totalDebits = entries.stream()
                .filter(entry -> entry.getSide() == LedgerSide.DEBIT)
                .map(LedgerEntry::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal totalCredits = entries.stream()
                .filter(entry -> entry.getSide() == LedgerSide.CREDIT)
                .map(LedgerEntry::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        assertEquals(
                0,
                totalDebits.compareTo(totalCredits)
        );
    }

    // =========================================================
    // TEST 2: DUPLICATE TRANSFER
    // =========================================================

    @Test
    void duplicateTransferShouldNotMoveMoneyTwice() {

        fundSender(new BigDecimal("1000.00"));

        TransferRequest request = new TransferRequest(
                senderAccountNumber,
                recipientAccountNumber,
                new BigDecimal("400.00"),
                "Duplicate transfer test"
        );

        String idempotencyKey =
                "it-duplicate-" + UUID.randomUUID();

        TransactionResponse firstResponse =
                transactionService.transfer(
                        senderUserId,
                        request,
                        idempotencyKey
                );

        TransactionResponse secondResponse =
                transactionService.transfer(
                        senderUserId,
                        request,
                        idempotencyKey
                );

        // Both calls must return the same transaction reference.
        assertEquals(
                firstResponse.transactionReference(),
                secondResponse.transactionReference()
        );

        Account sender = accountRepository
                .findByAccountNumber(senderAccountNumber)
                .orElseThrow();

        Account recipient = accountRepository
                .findByAccountNumber(recipientAccountNumber)
                .orElseThrow();

        // Money should move only once.
        assertEquals(
                0,
                new BigDecimal("600.00")
                        .compareTo(sender.getBalance())
        );

        assertEquals(
                0,
                new BigDecimal("400.00")
                        .compareTo(recipient.getBalance())
        );

        BankTransaction transaction =
                bankTransactionRepository
                        .findByTransactionReference(
                                firstResponse.transactionReference()
                        )
                        .orElseThrow();

        List<LedgerEntry> entries =
                ledgerEntryRepository
                        .findAllByTransaction_IdOrderByLineNumberAsc(
                                transaction.getId()
                        );

        assertEquals(2, entries.size());
    }

    // =========================================================
    // TEST 3: INSUFFICIENT SENDER BALANCE
    // =========================================================

    @Test
    void insufficientSenderBalanceShouldRollbackEntireTransfer() {

        // Neither account has any money.
        TransferRequest request = new TransferRequest(
                senderAccountNumber,
                recipientAccountNumber,
                new BigDecimal("500.00"),
                "Insufficient balance test"
        );

        assertThrows(
                InsufficientFundsException.class,
                () -> transactionService.transfer(
                        senderUserId,
                        request,
                        "it-insufficient-" + UUID.randomUUID()
                )
        );

        // Verify both balances remain unchanged.
        Account sender = accountRepository
                .findByAccountNumber(senderAccountNumber)
                .orElseThrow();

        Account recipient = accountRepository
                .findByAccountNumber(recipientAccountNumber)
                .orElseThrow();

        assertEquals(
                0,
                BigDecimal.ZERO.compareTo(sender.getBalance())
        );

        assertEquals(
                0,
                BigDecimal.ZERO.compareTo(recipient.getBalance())
        );

        // No failed transaction should remain in the database.
        List<BankTransaction> transactions =
                bankTransactionRepository
                        .findAllByInitiatedBy_IdOrderByCreatedAtDesc(
                                senderUserId
                        );

        assertTrue(transactions.isEmpty());
    }

    // =========================================================
    // TEST 4: SOURCE ACCOUNT OWNERSHIP VALIDATION
    // =========================================================

    @Test
    void customerCannotTransferFromAnotherCustomersAccount() {

        // Recipient attempts to transfer from the sender's account.
        TransferRequest request = new TransferRequest(
                senderAccountNumber,
                recipientAccountNumber,
                new BigDecimal("100.00"),
                "Unauthorized transfer attempt"
        );

        assertThrows(
                AccountNotFoundException.class,
                () -> transactionService.transfer(
                        recipientUserId,
                        request,
                        "it-unauthorized-" + UUID.randomUUID()
                )
        );

        // Neither account balance should change.
        Account sender = accountRepository
                .findByAccountNumber(senderAccountNumber)
                .orElseThrow();

        Account recipient = accountRepository
                .findByAccountNumber(recipientAccountNumber)
                .orElseThrow();

        assertEquals(
                0,
                BigDecimal.ZERO.compareTo(sender.getBalance())
        );

        assertEquals(
                0,
                BigDecimal.ZERO.compareTo(recipient.getBalance())
        );

        // The unauthorized transaction must not be saved.
        List<BankTransaction> transactions =
                bankTransactionRepository
                        .findAllByInitiatedBy_IdOrderByCreatedAtDesc(
                                recipientUserId
                        );

        assertTrue(transactions.isEmpty());
    }
}
