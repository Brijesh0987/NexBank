
package com.nexbank.integration;

import com.nexbank.dto.DepositRequest;
import com.nexbank.dto.TransferRequest;
import com.nexbank.dto.TransactionResponse;

import com.nexbank.entity.Account;
import com.nexbank.entity.AccountType;
import com.nexbank.entity.BankTransaction;
import com.nexbank.entity.FraudAlert;
import com.nexbank.entity.FraudDecision;
import com.nexbank.entity.FraudRiskLevel;
import com.nexbank.entity.LedgerEntry;
import com.nexbank.entity.TransactionStatus;
import com.nexbank.entity.TransactionType;
import com.nexbank.entity.User;

import com.nexbank.repository.AccountRepository;
import com.nexbank.repository.BankTransactionRepository;
import com.nexbank.repository.FraudAlertRepository;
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
class FraudDetectionIntegrationTest {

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
    private FraudAlertRepository fraudAlertRepository;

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

                            User sender = new User(
                                    "Fraud Test Sender",
                                    "fraud-sender-" + UUID.randomUUID()
                                            + "@example.com",
                                    "TestPasswordHash123!",
                                    "+919876543210"
                            );

                            User recipient = new User(
                                    "Fraud Test Recipient",
                                    "fraud-recipient-" + UUID.randomUUID()
                                            + "@example.com",
                                    "TestPasswordHash123!",
                                    "+919876543211"
                            );

                            User savedSender = userRepository.save(sender);
                            User savedRecipient = userRepository.save(recipient);

                            String senderNumber = generateAccountNumber();
                            String recipientNumber = generateAccountNumber();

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

                            ledgerAccountService.createCustomerLedgerAccount(
                                    savedSenderAccount
                            );

                            ledgerAccountService.createCustomerLedgerAccount(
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

    @AfterEach
    void cleanUp() {

        if (senderUserId == null || recipientUserId == null) {
            return;
        }

        new TransactionTemplate(transactionManager)
                .executeWithoutResult(status -> {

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

                    // Delete fraud alerts and ledger entries first.
                    for (BankTransaction transaction : transactions) {

                        fraudAlertRepository
                                .findByTransaction_Id(transaction.getId())
                                .ifPresent(fraudAlertRepository::delete);

                        List<LedgerEntry> entries =
                                ledgerEntryRepository
                                        .findAllByTransaction_IdOrderByLineNumberAsc(
                                                transaction.getId()
                                        );

                        ledgerEntryRepository.deleteAll(entries);
                    }

                    bankTransactionRepository.deleteAll(transactions);

                    // Remove customer ledger accounts.
                    ledgerAccountRepository
                            .findByBankAccount_Id(senderAccountId)
                            .ifPresent(ledgerAccountRepository::delete);

                    ledgerAccountRepository
                            .findByBankAccount_Id(recipientAccountId)
                            .ifPresent(ledgerAccountRepository::delete);

                    // Remove bank accounts and customers.
                    accountRepository.deleteById(senderAccountId);
                    accountRepository.deleteById(recipientAccountId);

                    userRepository.deleteById(senderUserId);
                    userRepository.deleteById(recipientUserId);
                });
    }

    // =========================================================
    // TEST 1: HIGH RISK - REVIEW REQUIRED
    // =========================================================

    @Test
    void highRiskTransferShouldRequireReviewWithoutMovingMoney() {

        // ₹1,00,000 = 40 points.
        // First-time recipient = 20 points.
        // Total = 60 points: HIGH / REVIEW.
        TransferRequest request = new TransferRequest(
                senderAccountNumber,
                recipientAccountNumber,
                new BigDecimal("100000.00"),
                "High risk review integration test"
        );

        TransactionResponse response =
                transactionService.transfer(
                        senderUserId,
                        request,
                        "fraud-review-" + UUID.randomUUID()
                );

        assertEquals(
                TransactionStatus.REVIEW_REQUIRED,
                response.status()
        );

        BankTransaction transaction =
                bankTransactionRepository
                        .findByTransactionReference(
                                response.transactionReference()
                        )
                        .orElseThrow();

        List<FraudAlert> alerts =
                fraudAlertRepository
                        .findByTransaction_Id(transaction.getId())
                        .map(List::of)
                        .orElseGet(List::of);

        assertEquals(1, alerts.size());

        FraudAlert alert = alerts.get(0);

        assertEquals(60, alert.getRiskScore());

        assertEquals(
                FraudRiskLevel.HIGH,
                alert.getRiskLevel()
        );

        assertEquals(
                FraudDecision.REVIEW,
                alert.getDecision()
        );

        // Neither account should receive or lose money.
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

        // No ledger postings should exist for the held transfer.
        List<LedgerEntry> entries =
                ledgerEntryRepository
                        .findAllByTransaction_IdOrderByLineNumberAsc(
                                transaction.getId()
                        );

        assertTrue(entries.isEmpty());
    }

    // =========================================================
    // TEST 2: CRITICAL RISK - BLOCKED
    // =========================================================

    @Test
    void criticalRiskTransferShouldBeBlockedWithoutMovingMoney() {

        // Create five completed transactions in the last ten minutes.
        // Each deposit is only ₹1 and is expected to be allowed.
        for (int i = 1; i <= 5; i++) {

            DepositRequest depositRequest = new DepositRequest(
                    senderAccountNumber,
                    new BigDecimal("1.00"),
                    "Fraud frequency seed transaction " + i
            );

            transactionService.deposit(
                    senderUserId,
                    depositRequest,
                    "fraud-seed-" + UUID.randomUUID()
            );
        }

        // Risk calculation:
        // ₹1,00,000 transaction = 40 points.
        // Five recent transactions = 35 points.
        // First-time recipient = 20 points.
        // Total = 95 points: CRITICAL / BLOCK.
        TransferRequest request = new TransferRequest(
                senderAccountNumber,
                recipientAccountNumber,
                new BigDecimal("100000.00"),
                "Critical fraud block integration test"
        );

        TransactionResponse response =
                transactionService.transfer(
                        senderUserId,
                        request,
                        "fraud-block-" + UUID.randomUUID()
                );

        assertEquals(
                TransactionStatus.BLOCKED,
                response.status()
        );

        BankTransaction transaction =
                bankTransactionRepository
                        .findByTransactionReference(
                                response.transactionReference()
                        )
                        .orElseThrow();

        FraudAlert alert = fraudAlertRepository
                .findByTransaction_Id(transaction.getId())
                .orElseThrow();

        assertEquals(95, alert.getRiskScore());

        assertEquals(
                FraudRiskLevel.CRITICAL,
                alert.getRiskLevel()
        );

        assertEquals(
                FraudDecision.BLOCK,
                alert.getDecision()
        );

        assertTrue(alert.getReasons().contains("₹1,00,000"));

        // Sender retains the five ₹1 deposits.
        // The blocked ₹1,00,000 transfer changes nothing.
        Account sender = accountRepository
                .findByAccountNumber(senderAccountNumber)
                .orElseThrow();

        Account recipient = accountRepository
                .findByAccountNumber(recipientAccountNumber)
                .orElseThrow();

        assertEquals(
                0,
                new BigDecimal("5.00").compareTo(sender.getBalance())
        );

        assertEquals(
                0,
                BigDecimal.ZERO.compareTo(recipient.getBalance())
        );

        // The blocked transaction must have no ledger entries.
        List<LedgerEntry> entries =
                ledgerEntryRepository
                        .findAllByTransaction_IdOrderByLineNumberAsc(
                                transaction.getId()
                        );

        assertTrue(entries.isEmpty());
    }
}
