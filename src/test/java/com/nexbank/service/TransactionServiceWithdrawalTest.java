
package com.nexbank.service;

import com.nexbank.dto.FraudAnalysisResult;
import com.nexbank.dto.TransactionResponse;
import com.nexbank.dto.WithdrawalRequest;
import com.nexbank.entity.*;
import com.nexbank.exception.AccountNotFoundException;
import com.nexbank.exception.InsufficientFundsException;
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

@ExtendWith(MockitoExtension.class)
class TransactionServiceWithdrawalTest {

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

    private static final String IDEMPOTENCY_KEY = "withdraw-2026-001";

    private static final String REQUEST_HASH = "c".repeat(64);

    private static final BigDecimal AMOUNT =
            new BigDecimal("500.00");

    private final WithdrawalRequest request =
            new WithdrawalRequest(
                    ACCOUNT_NUMBER,
                    AMOUNT,
                    "Test withdrawal"
            );

    private User createUser() {

        User user = mock(User.class);

        when(user.getId()).thenReturn(USER_ID);

        return user;
    }

    private Account createAccount(User user) {

        Account account = mock(Account.class);

        when(account.getId()).thenReturn(10L);
        when(account.getUser()).thenReturn(user);
        when(account.getAccountNumber()).thenReturn(ACCOUNT_NUMBER);
        when(account.getCurrency()).thenReturn("INR");

        return account;
    }

    private void prepareRequestHash(String hash) {

        when(requestHasher.hash(
                eq(TransactionType.WITHDRAWAL),
                eq(ACCOUNT_NUMBER),
                isNull(),
                eq(AMOUNT),
                eq("INR"),
                eq("Test withdrawal")
        )).thenReturn(hash);
    }

    @Test
    void successfulWithdrawalShouldCreateBalancedLedgerEntries() {

        User user = createUser();

        Account account = createAccount(user);

        LedgerAccount customerLedger = mock(LedgerAccount.class);

        LedgerAccount cashClearing = mock(LedgerAccount.class);

        when(customerLedger.getCurrency()).thenReturn("INR");

        when(cashClearing.getCurrency()).thenReturn("INR");

        when(userRepository.findByIdForUpdate(USER_ID))
                .thenReturn(Optional.of(user));

        prepareRequestHash(REQUEST_HASH);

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

        when(ledgerAccountService.getCustomerLedgerAccount(10L))
                .thenReturn(customerLedger);

        when(ledgerAccountService.getCashClearingAccount("INR"))
                .thenReturn(cashClearing);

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

        TransactionResponse response = transactionService.withdraw(
                USER_ID,
                request,
                IDEMPOTENCY_KEY
        );

        assertEquals(
                TransactionType.WITHDRAWAL,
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

        verify(account).debit(AMOUNT);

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
    void duplicateWithdrawalShouldNotDebitAccountTwice() {

        User user = mock(User.class);

        Account account = mock(Account.class);

        when(account.getCurrency()).thenReturn("INR");

        when(account.getAccountNumber()).thenReturn(ACCOUNT_NUMBER);

        when(userRepository.findByIdForUpdate(USER_ID))
                .thenReturn(Optional.of(user));

        prepareRequestHash(REQUEST_HASH);

        BankTransaction existing = new BankTransaction(
                UUID.randomUUID().toString(),
                IDEMPOTENCY_KEY,
                REQUEST_HASH,
                user,
                TransactionType.WITHDRAWAL,
                AMOUNT,
                "INR",
                account,
                null,
                "Test withdrawal"
        );

        existing.markCompleted();

        when(bankTransactionRepository
                .findByInitiatedBy_IdAndIdempotencyKey(
                        USER_ID,
                        IDEMPOTENCY_KEY
                ))
                .thenReturn(Optional.of(existing));

        TransactionResponse response = transactionService.withdraw(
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

        verify(account, never()).debit(any());

        verify(bankTransactionRepository, never())
                .save(any(BankTransaction.class));

        verify(ledgerEntryRepository, never())
                .saveAll(any());
    }

    @Test
    void insufficientFundsShouldRejectWithdrawal() {


        User user = createUser();

        Account account = mock(Account.class);

        when(account.getUser()).thenReturn(user);
        when(account.getCurrency()).thenReturn("INR");

        when(userRepository.findByIdForUpdate(USER_ID))
                .thenReturn(Optional.of(user));

        prepareRequestHash(REQUEST_HASH);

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

        doThrow(new InsufficientFundsException(
                "Insufficient account balance."
        )).when(account).debit(AMOUNT);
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
        assertThrows(
                InsufficientFundsException.class,
                () -> transactionService.withdraw(
                        USER_ID,
                        request,
                        IDEMPOTENCY_KEY
                )
        );

        verify(account).debit(AMOUNT);

        verify(ledgerEntryRepository, never())
                .saveAll(any());

        verify(ledgerAccountService, never())
                .getCustomerLedgerAccount(anyLong());
    }

    @Test
    void customerCannotWithdrawFromAnotherCustomersAccount() {

        User initiator = createUser();

        User accountOwner = mock(User.class);

        when(accountOwner.getId()).thenReturn(99L);

        Account account = mock(Account.class);

        when(account.getUser()).thenReturn(accountOwner);

        when(userRepository.findByIdForUpdate(USER_ID))
                .thenReturn(Optional.of(initiator));

        prepareRequestHash(REQUEST_HASH);

        when(bankTransactionRepository
                .findByInitiatedBy_IdAndIdempotencyKey(
                        USER_ID,
                        IDEMPOTENCY_KEY
                ))
                .thenReturn(Optional.empty());

        when(accountRepository.findByAccountNumberForUpdate(
                ACCOUNT_NUMBER
        )).thenReturn(Optional.of(account));

        assertThrows(
                AccountNotFoundException.class,
                () -> transactionService.withdraw(
                        USER_ID,
                        request,
                        IDEMPOTENCY_KEY
                )
        );

        verify(account, never()).debit(any());

        verify(bankTransactionRepository, never())
                .save(any(BankTransaction.class));

        verify(ledgerEntryRepository, never())
                .saveAll(any());
    }
}
