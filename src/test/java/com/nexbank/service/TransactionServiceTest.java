
package com.nexbank.service;

import com.nexbank.dto.DepositRequest;
import com.nexbank.dto.TransactionResponse;
import com.nexbank.entity.*;
import com.nexbank.exception.IdempotencyConflictException;
import com.nexbank.repository.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.StreamSupport;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import com.nexbank.dto.FraudAnalysisResult;

@ExtendWith(MockitoExtension.class)
class TransactionServiceTest {

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private BankTransactionRepository bankTransactionRepository;

    @Mock
    private LedgerEntryRepository ledgerEntryRepository;

    @Mock
    private LedgerAccountService ledgerAccountService;

    @Mock
    private TransactionRequestHasher requestHasher;
    @Mock
    private FraudDetectionService fraudDetectionService;

    @Mock
    private FraudAlertService fraudAlertService;

    @InjectMocks
    private TransactionService transactionService;

    private static final Long USER_ID = 7L;

    private static final String ACCOUNT_NUMBER = "123456789012";

    private static final String IDEMPOTENCY_KEY = "deposit-2026-001";

    private static final String REQUEST_HASH = "a".repeat(64);

    private static final BigDecimal AMOUNT =
            new BigDecimal("1000.00");

    private final DepositRequest request =
            new DepositRequest(
                    ACCOUNT_NUMBER,
                    AMOUNT,
                    "Test deposit"
            );

    private User createUserWithId() {

        User user = mock(User.class);

        when(user.getId()).thenReturn(USER_ID);

        return user;
    }

    private Account createAccountForNewDeposit(User user) {

        Account account = mock(Account.class);

        when(account.getId()).thenReturn(10L);
        when(account.getUser()).thenReturn(user);
        when(account.getAccountNumber()).thenReturn(ACCOUNT_NUMBER);
        when(account.getCurrency()).thenReturn("INR");

        return account;
    }

    @Test
    void depositShouldCreateCompletedTransactionAndBalancedLedgerEntries() {

        User user = createUserWithId();

        Account account = createAccountForNewDeposit(user);

        LedgerAccount cashClearing = mock(LedgerAccount.class);

        LedgerAccount customerLedger = mock(LedgerAccount.class);

        when(cashClearing.getCurrency()).thenReturn("INR");

        when(customerLedger.getCurrency()).thenReturn("INR");

        when(userRepository.findByIdForUpdate(USER_ID))
                .thenReturn(Optional.of(user));

        when(requestHasher.hash(
                eq(TransactionType.DEPOSIT),
                isNull(),
                eq(ACCOUNT_NUMBER),
                eq(AMOUNT),
                eq("INR"),
                eq("Test deposit")
        )).thenReturn(REQUEST_HASH);

        when(bankTransactionRepository
                .findByInitiatedBy_IdAndIdempotencyKey(
                        USER_ID,
                        IDEMPOTENCY_KEY
                ))
                .thenReturn(Optional.empty());

        when(accountRepository.findByAccountNumberForUpdate(
                ACCOUNT_NUMBER
        )).thenReturn(Optional.of(account));

        when(bankTransactionRepository.save(
                any(BankTransaction.class)
        )).thenAnswer(invocation -> invocation.getArgument(0));

        when(ledgerAccountService.getCashClearingAccount("INR"))
                .thenReturn(cashClearing);

        when(ledgerAccountService.getCustomerLedgerAccount(10L))
                .thenReturn(customerLedger);
        when(fraudDetectionService.analyzeTransaction(
                anyLong(),
                any(BigDecimal.class),
                any(TransactionType.class),
                nullable(String.class)
        )).thenReturn(
                new FraudAnalysisResult(
                        0,
                        FraudRiskLevel.LOW,
                        FraudDecision.ALLOW,
                        List.of("No suspicious activity was detected.")
                )
        );


        TransactionResponse response = transactionService.deposit(
                USER_ID,
                request,
                IDEMPOTENCY_KEY
        );

        assertEquals(
                TransactionType.DEPOSIT,
                response.transactionType()
        );

        assertEquals(
                TransactionStatus.COMPLETED,
                response.status()
        );

        assertEquals(
                0,
                AMOUNT.compareTo(response.amount())
        );

        verify(account).credit(AMOUNT);

        verify(ledgerEntryRepository).saveAll(
                argThat((Iterable<LedgerEntry> entries) -> {

                    List<LedgerEntry> postedEntries =
                            StreamSupport.stream(
                                    entries.spliterator(),
                                    false
                            ).toList();

                    return postedEntries.size() == 2
                            && postedEntries.get(0).getSide()
                            == LedgerSide.DEBIT
                            && postedEntries.get(1).getSide()
                            == LedgerSide.CREDIT
                            && postedEntries.get(0).getAmount()
                            .compareTo(AMOUNT) == 0
                            && postedEntries.get(1).getAmount()
                            .compareTo(AMOUNT) == 0;
                })
        );
    }

    @Test
    void duplicateDepositWithSameKeyAndSameRequestShouldReturnExistingTransaction() {

        // No unnecessary User ID stubbing in this test.
        User user = mock(User.class);

        Account account = mock(Account.class);

        when(account.getCurrency()).thenReturn("INR");

        when(account.getAccountNumber()).thenReturn(ACCOUNT_NUMBER);

        when(userRepository.findByIdForUpdate(USER_ID))
                .thenReturn(Optional.of(user));

        when(requestHasher.hash(
                eq(TransactionType.DEPOSIT),
                isNull(),
                eq(ACCOUNT_NUMBER),
                eq(AMOUNT),
                eq("INR"),
                eq("Test deposit")
        )).thenReturn(REQUEST_HASH);

        BankTransaction existing = new BankTransaction(
                UUID.randomUUID().toString(),
                IDEMPOTENCY_KEY,
                REQUEST_HASH,
                user,
                TransactionType.DEPOSIT,
                AMOUNT,
                "INR",
                null,
                account,
                "Test deposit"
        );

        existing.markCompleted();

        when(bankTransactionRepository
                .findByInitiatedBy_IdAndIdempotencyKey(
                        USER_ID,
                        IDEMPOTENCY_KEY
                ))
                .thenReturn(Optional.of(existing));

        TransactionResponse response = transactionService.deposit(
                USER_ID,
                request,
                IDEMPOTENCY_KEY
        );

        assertEquals(
                TransactionStatus.COMPLETED,
                response.status()
        );

        verify(accountRepository, never())
                .findByAccountNumberForUpdate(anyString());

        verify(bankTransactionRepository, never())
                .save(any(BankTransaction.class));

        verify(ledgerEntryRepository, never())
                .saveAll(anyList());
    }

    @Test
    void reusingIdempotencyKeyForDifferentRequestShouldBeRejected() {

        // Only stub what this test actually uses.
        User user = mock(User.class);

        Account account = mock(Account.class);

        when(account.getCurrency()).thenReturn("INR");

        when(userRepository.findByIdForUpdate(USER_ID))
                .thenReturn(Optional.of(user));

        when(requestHasher.hash(
                eq(TransactionType.DEPOSIT),
                isNull(),
                eq(ACCOUNT_NUMBER),
                eq(AMOUNT),
                eq("INR"),
                eq("Test deposit")
        )).thenReturn("b".repeat(64));

        BankTransaction existing = new BankTransaction(
                UUID.randomUUID().toString(),
                IDEMPOTENCY_KEY,
                REQUEST_HASH,
                user,
                TransactionType.DEPOSIT,
                AMOUNT,
                "INR",
                null,
                account,
                "Test deposit"
        );

        when(bankTransactionRepository
                .findByInitiatedBy_IdAndIdempotencyKey(
                        USER_ID,
                        IDEMPOTENCY_KEY
                ))
                .thenReturn(Optional.of(existing));

        assertThrows(
                IdempotencyConflictException.class,
                () -> transactionService.deposit(
                        USER_ID,
                        request,
                        IDEMPOTENCY_KEY
                )
        );

        verify(accountRepository, never())
                .findByAccountNumberForUpdate(anyString());

        verify(account, never()).credit(any());
    }
}
