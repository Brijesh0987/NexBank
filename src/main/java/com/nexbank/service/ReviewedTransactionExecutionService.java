
package com.nexbank.service;

import com.nexbank.entity.Account;
import com.nexbank.entity.BankTransaction;
import com.nexbank.entity.LedgerAccount;
import com.nexbank.entity.LedgerEntry;
import com.nexbank.entity.LedgerSide;
import com.nexbank.entity.TransactionStatus;
import com.nexbank.entity.TransactionType;

import com.nexbank.exception.AccountNotFoundException;

import com.nexbank.repository.AccountRepository;
import com.nexbank.repository.BankTransactionRepository;
import com.nexbank.repository.LedgerEntryRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class ReviewedTransactionExecutionService {

    private static final String SUPPORTED_CURRENCY = "INR";

    private final BankTransactionRepository bankTransactionRepository;
    private final AccountRepository accountRepository;
    private final LedgerEntryRepository ledgerEntryRepository;
    private final LedgerAccountService ledgerAccountService;

    public ReviewedTransactionExecutionService(
            BankTransactionRepository bankTransactionRepository,
            AccountRepository accountRepository,
            LedgerEntryRepository ledgerEntryRepository,
            LedgerAccountService ledgerAccountService
    ) {
        this.bankTransactionRepository = bankTransactionRepository;
        this.accountRepository = accountRepository;
        this.ledgerEntryRepository = ledgerEntryRepository;
        this.ledgerAccountService = ledgerAccountService;
    }

    /**
     * Executes a transaction previously held for fraud review.
     *
     * This method must participate in the same transaction as
     * the fraud-alert resolution operation.
     */
    @Transactional
    public BankTransaction executeAfterReview(Long transactionId) {

        if (transactionId == null || transactionId <= 0) {
            throw new IllegalArgumentException(
                    "A valid transaction ID is required."
            );
        }

        // Lock the transaction to prevent duplicate execution.
        BankTransaction transaction =
                bankTransactionRepository.findByIdForUpdate(transactionId)
                        .orElseThrow(() ->
                                new IllegalArgumentException(
                                        "Bank transaction was not found."
                                )
                        );

        // Only transactions held for review can be released.
        if (transaction.getStatus()
                != TransactionStatus.REVIEW_REQUIRED) {

            throw new IllegalStateException(
                    "Only review-required transactions can be executed after investigation."
            );
        }

        // The current NexBank transaction engine supports INR only.
        if (!SUPPORTED_CURRENCY.equals(transaction.getCurrency())) {
            throw new IllegalStateException(
                    "Reviewed transaction execution currently supports INR only."
            );
        }

        // Execute the original transaction using its stored details.
        switch (transaction.getTransactionType()) {

            case DEPOSIT ->
                    executeDeposit(transaction);

            case WITHDRAWAL ->
                    executeWithdrawal(transaction);

            case TRANSFER ->
                    executeTransfer(transaction);
        }

        // Mark complete only after the balance and ledger operations succeed.
        transaction.markCompletedAfterReview();

        return bankTransactionRepository.save(transaction);
    }

    // ----------------------------------------------------
    // DEPOSIT
    // ----------------------------------------------------

    private void executeDeposit(BankTransaction transaction) {

        Account originalDestination =
                transaction.getDestinationAccount();

        if (originalDestination == null) {
            throw new IllegalStateException(
                    "Reviewed deposit has no destination account."
            );
        }

        // Lock the destination account.
        Account destination = lockAccount(
                originalDestination.getAccountNumber()
        );

        validateAccountCurrency(destination, transaction);

        // Credit the customer's balance.
        destination.credit(transaction.getAmount());

        // Retrieve the required ledger accounts.
        LedgerAccount cashClearing =
                ledgerAccountService.getCashClearingAccount(
                        transaction.getCurrency()
                );

        LedgerAccount customerLedger =
                ledgerAccountService.getCustomerLedgerAccount(
                        destination.getId()
                );

        // Double-entry accounting:
        // Debit cash clearing.
        // Credit customer deposit liability.
        LedgerEntry debitEntry = new LedgerEntry(
                transaction,
                cashClearing,
                1,
                LedgerSide.DEBIT,
                transaction.getAmount()
        );

        LedgerEntry creditEntry = new LedgerEntry(
                transaction,
                customerLedger,
                2,
                LedgerSide.CREDIT,
                transaction.getAmount()
        );

        ledgerEntryRepository.saveAll(
                List.of(debitEntry, creditEntry)
        );
    }

    // ----------------------------------------------------
    // WITHDRAWAL
    // ----------------------------------------------------

    private void executeWithdrawal(BankTransaction transaction) {

        Account originalSource = transaction.getSourceAccount();

        if (originalSource == null) {
            throw new IllegalStateException(
                    "Reviewed withdrawal has no source account."
            );
        }

        // Lock the source account.
        Account source = lockAccount(
                originalSource.getAccountNumber()
        );

        validateAccountCurrency(source, transaction);

        // Debit the customer's balance.
        source.debit(transaction.getAmount());

        // Retrieve the required ledger accounts.
        LedgerAccount customerLedger =
                ledgerAccountService.getCustomerLedgerAccount(
                        source.getId()
                );

        LedgerAccount cashClearing =
                ledgerAccountService.getCashClearingAccount(
                        transaction.getCurrency()
                );

        // Double-entry accounting:
        // Debit customer deposit liability.
        // Credit cash clearing.
        LedgerEntry debitEntry = new LedgerEntry(
                transaction,
                customerLedger,
                1,
                LedgerSide.DEBIT,
                transaction.getAmount()
        );

        LedgerEntry creditEntry = new LedgerEntry(
                transaction,
                cashClearing,
                2,
                LedgerSide.CREDIT,
                transaction.getAmount()
        );

        ledgerEntryRepository.saveAll(
                List.of(debitEntry, creditEntry)
        );
    }

    // ----------------------------------------------------
    // TRANSFER
    // ----------------------------------------------------

    private void executeTransfer(BankTransaction transaction) {

        Account originalSource = transaction.getSourceAccount();
        Account originalDestination =
                transaction.getDestinationAccount();

        if (originalSource == null || originalDestination == null) {
            throw new IllegalStateException(
                    "Reviewed transfer must have source and destination accounts."
            );
        }

        String sourceNumber = originalSource.getAccountNumber();
        String destinationNumber =
                originalDestination.getAccountNumber();

        // Lock both accounts in ascending database ID order.
        List<Account> lockedAccounts =
                accountRepository.findAccountsForUpdateInIdOrder(
                        List.of(sourceNumber, destinationNumber)
                );

        if (lockedAccounts.size() != 2) {
            throw new AccountNotFoundException();
        }

        Account source = lockedAccounts.stream()
                .filter(account ->
                        account.getAccountNumber().equals(sourceNumber))
                .findFirst()
                .orElseThrow(AccountNotFoundException::new);

        Account destination = lockedAccounts.stream()
                .filter(account ->
                        account.getAccountNumber().equals(destinationNumber))
                .findFirst()
                .orElseThrow(AccountNotFoundException::new);

        validateAccountCurrency(source, transaction);
        validateAccountCurrency(destination, transaction);

        // Debit sender and credit recipient.
        source.debit(transaction.getAmount());
        destination.credit(transaction.getAmount());

        // Retrieve both customer ledger accounts.
        LedgerAccount sourceLedger =
                ledgerAccountService.getCustomerLedgerAccount(
                        source.getId()
                );

        LedgerAccount destinationLedger =
                ledgerAccountService.getCustomerLedgerAccount(
                        destination.getId()
                );

        // Double-entry accounting:
        // Debit sender's deposit liability.
        // Credit recipient's deposit liability.
        LedgerEntry debitEntry = new LedgerEntry(
                transaction,
                sourceLedger,
                1,
                LedgerSide.DEBIT,
                transaction.getAmount()
        );

        LedgerEntry creditEntry = new LedgerEntry(
                transaction,
                destinationLedger,
                2,
                LedgerSide.CREDIT,
                transaction.getAmount()
        );

        ledgerEntryRepository.saveAll(
                List.of(debitEntry, creditEntry)
        );
    }

    // ----------------------------------------------------
    // ACCOUNT LOCKING AND VALIDATION
    // ----------------------------------------------------

    private Account lockAccount(String accountNumber) {

        if (accountNumber == null || accountNumber.isBlank()) {
            throw new IllegalStateException(
                    "Transaction account number is missing."
            );
        }

        return accountRepository
                .findByAccountNumberForUpdate(accountNumber)
                .orElseThrow(AccountNotFoundException::new);
    }

    private void validateAccountCurrency(
            Account account,
            BankTransaction transaction
    ) {

        if (!transaction.getCurrency().equals(account.getCurrency())) {
            throw new IllegalStateException(
                    "Account currency does not match the transaction currency."
            );
        }
    }
}
