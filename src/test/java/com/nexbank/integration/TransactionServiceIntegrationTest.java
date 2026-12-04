
package com.nexbank.integration;

import com.nexbank.dto.DepositRequest;
import com.nexbank.dto.TransactionResponse;
import com.nexbank.entity.Account;
import com.nexbank.entity.AccountType;
import com.nexbank.entity.BankTransaction;
import com.nexbank.entity.LedgerEntry;
import com.nexbank.entity.LedgerSide;
import com.nexbank.entity.TransactionStatus;
import com.nexbank.entity.User;
import com.nexbank.repository.AccountRepository;
import com.nexbank.repository.BankTransactionRepository;
import com.nexbank.repository.LedgerEntryRepository;
import com.nexbank.repository.UserRepository;
import com.nexbank.service.LedgerAccountService;
import com.nexbank.service.TransactionService;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class TransactionServiceIntegrationTest {

    @Autowired
    private TransactionService transactionService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private LedgerAccountService ledgerAccountService;

    @Autowired
    private BankTransactionRepository bankTransactionRepository;

    @Autowired
    private LedgerEntryRepository ledgerEntryRepository;

    @Autowired
    private EntityManager entityManager;

    private Long userId;

    private String accountNumber;

    private static final BigDecimal AMOUNT =
            new BigDecimal("1250.50");

    private static final String IDEMPOTENCY_KEY =
            "integration-deposit-001";

    @BeforeEach
    void setUp() {

        User user = new User(
                "Integration Customer",
                "deposit.integration@example.com",
                "TestPasswordHash123!",
                "+919876543210"
        );

        User savedUser = userRepository.save(user);

        Account account = new Account(
                "900000000001",
                savedUser,
                AccountType.SAVINGS
        );

        Account savedAccount = accountRepository.save(account);

        ledgerAccountService.createCustomerLedgerAccount(
                savedAccount
        );

        userId = savedUser.getId();

        accountNumber = savedAccount.getAccountNumber();

        entityManager.flush();
    }

    @Test
    void depositShouldPersistBalanceTransactionAndLedgerEntries() {

        DepositRequest request = new DepositRequest(
                accountNumber,
                AMOUNT,
                "Integration test deposit"
        );

        TransactionResponse response = transactionService.deposit(
                userId,
                request,
                IDEMPOTENCY_KEY
        );

        assertEquals(
                TransactionStatus.COMPLETED,
                response.status()
        );

        assertEquals(
                0,
                AMOUNT.compareTo(response.amount())
        );

        // Flush and clear so we verify data retrieved from the database.
        entityManager.flush();
        entityManager.clear();

        Account persistedAccount = accountRepository
                .findByAccountNumber(accountNumber)
                .orElseThrow();

        assertEquals(
                0,
                AMOUNT.compareTo(persistedAccount.getBalance())
        );

        BankTransaction persistedTransaction =
                bankTransactionRepository
                        .findByTransactionReference(
                                response.transactionReference()
                        )
                        .orElseThrow();

        assertEquals(
                TransactionStatus.COMPLETED,
                persistedTransaction.getStatus()
        );

        List<LedgerEntry> entries =
                ledgerEntryRepository
                        .findAllByTransaction_IdOrderByLineNumberAsc(
                                persistedTransaction.getId()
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
                AMOUNT.compareTo(entries.get(0).getAmount())
        );

        assertEquals(
                0,
                AMOUNT.compareTo(entries.get(1).getAmount())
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

    @Test
    void repeatedDepositWithSameIdempotencyKeyShouldNotDuplicateMoney() {

        DepositRequest request = new DepositRequest(
                accountNumber,
                AMOUNT,
                "Integration test deposit"
        );

        TransactionResponse firstResponse =
                transactionService.deposit(
                        userId,
                        request,
                        IDEMPOTENCY_KEY
                );

        TransactionResponse secondResponse =
                transactionService.deposit(
                        userId,
                        request,
                        IDEMPOTENCY_KEY
                );

        assertEquals(
                firstResponse.transactionReference(),
                secondResponse.transactionReference()
        );

        entityManager.flush();
        entityManager.clear();

        Account persistedAccount = accountRepository
                .findByAccountNumber(accountNumber)
                .orElseThrow();

        // The balance must increase only once.
        assertEquals(
                0,
                AMOUNT.compareTo(persistedAccount.getBalance())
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

        // Repeating the request must not create additional ledger entries.
        assertEquals(2, entries.size());
    }
}
