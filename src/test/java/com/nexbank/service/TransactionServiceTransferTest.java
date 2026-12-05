
package com.nexbank.service;

import com.nexbank.dto.FraudAnalysisResult;
import com.nexbank.dto.TransactionResponse;
import com.nexbank.dto.TransferRequest;
import com.nexbank.entity.*;
import com.nexbank.exception.AccountNotFoundException;
import com.nexbank.exception.IdempotencyConflictException;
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
class TransactionServiceTransferTest {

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

    private static final String SOURCE_NUMBER = "123456789012";

    private static final String DESTINATION_NUMBER = "987654321098";

    private static final String IDEMPOTENCY_KEY = "transfer-2026-001";

    private static final String REQUEST_HASH = "d".repeat(64);

    private static final BigDecimal AMOUNT =
            new BigDecimal("500.00");

    private final TransferRequest request =
            new TransferRequest(
                    SOURCE_NUMBER,
                    DESTINATION_NUMBER,
                    AMOUNT,
                    "Test transfer"
            );

    private User createInitiator() {

        User user = mock(User.class);

        when(user.getId()).thenReturn(USER_ID);

        return user;
    }

    private Account createSourceAccount(User owner) {

        Account account = mock(Account.class);

        when(account.getId()).thenReturn(10L);
        when(account.getUser()).thenReturn(owner);
        when(account.getAccountNumber()).thenReturn(SOURCE_NUMBER);
        when(account.getCurrency()).thenReturn("INR");

        return account;
    }

    private Account createDestinationAccount() {

        Account account = mock(Account.class);

        when(account.getId()).thenReturn(20L);
        when(account.getAccountNumber()).thenReturn(DESTINATION_NUMBER);
        when(account.getCurrency()).thenReturn("INR");

        return account;
    }

    private void prepareRequestHash(String hash) {

        when(requestHasher.hash(
                eq(TransactionType.TRANSFER),
                eq(SOURCE_NUMBER),
                eq(DESTINATION_NUMBER),
                eq(AMOUNT),
                eq("INR"),
                eq("Test transfer")
        )).thenReturn(hash);
    }

    @Test
    void successfulTransferShouldCreateBalancedLedgerEntries() {

        User initiator = createInitiator();

        Account source = createSourceAccount(initiator);

        Account destination = createDestinationAccount();

        LedgerAccount sourceLedger = mock(LedgerAccount.class);

        LedgerAccount destinationLedger = mock(LedgerAccount.class);

        when(sourceLedger.getCurrency()).thenReturn("INR");

        when(destinationLedger.getCurrency()).thenReturn("INR");

        when(userRepository.findByIdForUpdate(USER_ID))
                .thenReturn(Optional.of(initiator));

        prepareRequestHash(REQUEST_HASH);

        when(bankTransactionRepository
                .findByInitiatedBy_IdAndIdempotencyKey(
                        USER_ID,
                        IDEMPOTENCY_KEY
                ))
                .thenReturn(Optional.empty());

        when(accountRepository.findAccountsForUpdateInIdOrder(
                List.of(SOURCE_NUMBER, DESTINATION_NUMBER)
        )).thenReturn(List.of(source, destination));

        when(bankTransactionRepository.save(
                any(BankTransaction.class)
        )).thenAnswer(invocation -> invocation.getArgument(0));

        when(ledgerAccountService.getCustomerLedgerAccount(10L))
                .thenReturn(sourceLedger);

        when(ledgerAccountService.getCustomerLedgerAccount(20L))
                .thenReturn(destinationLedger);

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

        TransactionResponse response = transactionService.transfer(
                USER_ID,
                request,
                IDEMPOTENCY_KEY
        );

        assertEquals(
                TransactionType.TRANSFER,
                response.transactionType()
        );

        assertEquals(
                TransactionStatus.COMPLETED,
                response.status()
        );

        assertEquals(0, AMOUNT.compareTo(response.amount()));

        assertEquals(SOURCE_NUMBER, response.sourceAccountNumber());

        assertEquals(
                DESTINATION_NUMBER,
                response.destinationAccountNumber()
        );

        verify(source).debit(AMOUNT);

        verify(destination).credit(AMOUNT);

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

        verify(ledgerAccountService, never())
                .getCashClearingAccount(anyString());
    }

    @Test
    void duplicateTransferShouldNotMoveMoneyTwice() {

        User initiator = mock(User.class);

        Account source = createSourceAccountWithoutOwner();

        Account destination = createDestinationAccount();

        when(userRepository.findByIdForUpdate(USER_ID))
                .thenReturn(Optional.of(initiator));

        prepareRequestHash(REQUEST_HASH);

        BankTransaction existing = new BankTransaction(
                UUID.randomUUID().toString(),
                IDEMPOTENCY_KEY,
                REQUEST_HASH,
                initiator,
                TransactionType.TRANSFER,
                AMOUNT,
                "INR",
                source,
                destination,
                "Test transfer"
        );

        existing.markCompleted();

        when(bankTransactionRepository
                .findByInitiatedBy_IdAndIdempotencyKey(
                        USER_ID,
                        IDEMPOTENCY_KEY
                ))
                .thenReturn(Optional.of(existing));

        TransactionResponse response = transactionService.transfer(
                USER_ID,
                request,
                IDEMPOTENCY_KEY
        );

        assertEquals(
                TransactionStatus.COMPLETED,
                response.status()
        );

        verify(accountRepository, never())
                .findAccountsForUpdateInIdOrder(anyList());

        verify(bankTransactionRepository, never())
                .save(any(BankTransaction.class));

        verify(source, never()).debit(any());

        verify(destination, never()).credit(any());

        verify(ledgerEntryRepository, never())
                .saveAll(any());
    }

    @Test
    void reusedIdempotencyKeyWithDifferentRequestShouldBeRejected() {

        User initiator = mock(User.class);

        // Only stub fields used by BankTransaction validation.
        Account source = createAccountForExistingTransaction(
                10L
        );

        Account destination = createAccountForExistingTransaction(
                20L
        );

        when(userRepository.findByIdForUpdate(USER_ID))
                .thenReturn(Optional.of(initiator));

        prepareRequestHash("e".repeat(64));

        BankTransaction existing = new BankTransaction(
                UUID.randomUUID().toString(),
                IDEMPOTENCY_KEY,
                REQUEST_HASH,
                initiator,
                TransactionType.TRANSFER,
                AMOUNT,
                "INR",
                source,
                destination,
                "Test transfer"
        );

        when(bankTransactionRepository
                .findByInitiatedBy_IdAndIdempotencyKey(
                        USER_ID,
                        IDEMPOTENCY_KEY
                ))
                .thenReturn(Optional.of(existing));

        assertThrows(
                IdempotencyConflictException.class,
                () -> transactionService.transfer(
                        USER_ID,
                        request,
                        IDEMPOTENCY_KEY
                )
        );

        verify(accountRepository, never())
                .findAccountsForUpdateInIdOrder(anyList());

        verify(source, never()).debit(any());

        verify(destination, never()).credit(any());
    }

    @Test
    void insufficientSenderBalanceShouldRejectTransfer() {

        User initiator = createInitiator();

        Account source = createSourceAccount(initiator);

        Account destination = createDestinationAccount();

        when(userRepository.findByIdForUpdate(USER_ID))
                .thenReturn(Optional.of(initiator));

        prepareRequestHash(REQUEST_HASH);

        when(bankTransactionRepository
                .findByInitiatedBy_IdAndIdempotencyKey(
                        USER_ID,
                        IDEMPOTENCY_KEY
                ))
                .thenReturn(Optional.empty());

        when(accountRepository.findAccountsForUpdateInIdOrder(
                List.of(SOURCE_NUMBER, DESTINATION_NUMBER)
        )).thenReturn(List.of(source, destination));

        when(bankTransactionRepository.save(
                any(BankTransaction.class)
        )).thenAnswer(invocation -> invocation.getArgument(0));

        doThrow(new InsufficientFundsException(
                "Insufficient account balance."
        )).when(source).debit(AMOUNT);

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
                () -> transactionService.transfer(
                        USER_ID,
                        request,
                        IDEMPOTENCY_KEY
                )
        );

        verify(source).debit(AMOUNT);

        verify(destination, never()).credit(any());

        verify(ledgerEntryRepository, never())
                .saveAll(any());

        verify(ledgerAccountService, never())
                .getCustomerLedgerAccount(anyLong());
    }

    @Test
    void customerCannotTransferFromAnotherCustomersAccount() {

        User initiator = createInitiator();

        User anotherOwner = mock(User.class);

        when(anotherOwner.getId()).thenReturn(99L);

        Account source = mock(Account.class);

        when(source.getUser()).thenReturn(anotherOwner);

        when(source.getAccountNumber()).thenReturn(SOURCE_NUMBER);

        // Only the account number is needed for this ownership check.
        Account destination = mock(Account.class);

        when(destination.getAccountNumber())
                .thenReturn(DESTINATION_NUMBER);

        when(userRepository.findByIdForUpdate(USER_ID))
                .thenReturn(Optional.of(initiator));

        prepareRequestHash(REQUEST_HASH);

        when(bankTransactionRepository
                .findByInitiatedBy_IdAndIdempotencyKey(
                        USER_ID,
                        IDEMPOTENCY_KEY
                ))
                .thenReturn(Optional.empty());

        when(accountRepository.findAccountsForUpdateInIdOrder(
                List.of(SOURCE_NUMBER, DESTINATION_NUMBER)
        )).thenReturn(List.of(source, destination));

        assertThrows(
                AccountNotFoundException.class,
                () -> transactionService.transfer(
                        USER_ID,
                        request,
                        IDEMPOTENCY_KEY
                )
        );

        verify(source, never()).debit(any());

        verify(destination, never()).credit(any());

        verify(bankTransactionRepository, never())
                .save(any(BankTransaction.class));

        verify(ledgerEntryRepository, never())
                .saveAll(any());
    }

    private Account createSourceAccountWithoutOwner() {

        Account account = mock(Account.class);

        when(account.getId()).thenReturn(10L);

        when(account.getAccountNumber()).thenReturn(SOURCE_NUMBER);

        when(account.getCurrency()).thenReturn("INR");

        return account;
    }

    private Account createAccountForExistingTransaction(Long accountId) {

        Account account = mock(Account.class);

        when(account.getId()).thenReturn(accountId);

        when(account.getCurrency()).thenReturn("INR");

        return account;
    }
}
