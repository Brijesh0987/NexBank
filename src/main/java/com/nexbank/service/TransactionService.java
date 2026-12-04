
package com.nexbank.service;

import com.nexbank.dto.DepositRequest;
import com.nexbank.dto.WithdrawalRequest;
import com.nexbank.dto.TransferRequest;
import com.nexbank.dto.TransactionResponse;

import com.nexbank.entity.Account;
import com.nexbank.entity.BankTransaction;
import com.nexbank.entity.LedgerAccount;
import com.nexbank.entity.LedgerEntry;
import com.nexbank.entity.LedgerSide;
import com.nexbank.entity.TransactionType;
import com.nexbank.entity.User;

import com.nexbank.exception.AccountNotFoundException;
import com.nexbank.exception.IdempotencyConflictException;
import com.nexbank.exception.UserNotFoundException;

import com.nexbank.repository.AccountRepository;
import com.nexbank.repository.BankTransactionRepository;
import com.nexbank.repository.LedgerEntryRepository;
import com.nexbank.repository.UserRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Service
public class TransactionService {

    private static final String DEFAULT_CURRENCY = "INR";

    private final AccountRepository accountRepository;
    private final UserRepository userRepository;
    private final BankTransactionRepository bankTransactionRepository;
    private final LedgerEntryRepository ledgerEntryRepository;
    private final LedgerAccountService ledgerAccountService;
    private final TransactionRequestHasher requestHasher;

    public TransactionService(
            AccountRepository accountRepository,
            UserRepository userRepository,
            BankTransactionRepository bankTransactionRepository,
            LedgerEntryRepository ledgerEntryRepository,
            LedgerAccountService ledgerAccountService,
            TransactionRequestHasher requestHasher
    ) {
        this.accountRepository = accountRepository;
        this.userRepository = userRepository;
        this.bankTransactionRepository = bankTransactionRepository;
        this.ledgerEntryRepository = ledgerEntryRepository;
        this.ledgerAccountService = ledgerAccountService;
        this.requestHasher = requestHasher;
    }

    // =========================================================
    // DEPOSIT
    // =========================================================

    @Transactional
    public TransactionResponse deposit(
            Long userId,
            DepositRequest request,
            String idempotencyKey
    ) {

        validateDepositRequest(request);

        String normalizedKey = validateIdempotencyKey(idempotencyKey);

        // Lock the initiating customer.
        User initiator = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new UserNotFoundException(userId));

        String accountNumber = request.accountNumber().trim();

        // Generate a stable fingerprint of the request.
        String requestHash = requestHasher.hash(
                TransactionType.DEPOSIT,
                null,
                accountNumber,
                request.amount(),
                DEFAULT_CURRENCY,
                request.description()
        );

        // Check whether this customer has already submitted this request.
        var existingTransaction =
                bankTransactionRepository
                        .findByInitiatedBy_IdAndIdempotencyKey(
                                userId,
                                normalizedKey
                        );

        if (existingTransaction.isPresent()) {

            BankTransaction existing = existingTransaction.get();

            if (!existing.getRequestHash().equals(requestHash)) {
                throw new IdempotencyConflictException(
                        "This idempotency key was already used for a different transaction."
                );
            }

            return TransactionResponse.from(existing);
        }

        // Lock the customer's bank account.
        Account account = accountRepository
                .findByAccountNumberForUpdate(accountNumber)
                .orElseThrow(AccountNotFoundException::new);

        // Customers can deposit only into their own accounts.
        if (!account.getUser().getId().equals(initiator.getId())) {
            throw new AccountNotFoundException();
        }

        String currency = account.getCurrency();

        if (!DEFAULT_CURRENCY.equals(currency)) {
            throw new IllegalArgumentException(
                    "This transaction currently supports INR accounts only."
            );
        }

        // Create the deposit transaction.
        BankTransaction transaction = new BankTransaction(
                UUID.randomUUID().toString(),
                normalizedKey,
                requestHash,
                initiator,
                TransactionType.DEPOSIT,
                request.amount(),
                currency,
                null,
                account,
                request.description()
        );

        BankTransaction savedTransaction =
                bankTransactionRepository.save(transaction);

        // Increase the bank account balance.
        account.credit(savedTransaction.getAmount());

        // Retrieve the two ledger accounts.
        LedgerAccount cashClearing =
                ledgerAccountService.getCashClearingAccount(currency);

        LedgerAccount customerLedger =
                ledgerAccountService.getCustomerLedgerAccount(account.getId());

        // Double-entry accounting:
        // Debit cash clearing, credit customer deposit liability.
        LedgerEntry debitEntry = new LedgerEntry(
                savedTransaction,
                cashClearing,
                1,
                LedgerSide.DEBIT,
                savedTransaction.getAmount()
        );

        LedgerEntry creditEntry = new LedgerEntry(
                savedTransaction,
                customerLedger,
                2,
                LedgerSide.CREDIT,
                savedTransaction.getAmount()
        );

        ledgerEntryRepository.saveAll(
                List.of(debitEntry, creditEntry)
        );

        // Complete after both ledger entries are created.
        savedTransaction.markCompleted();

        return TransactionResponse.from(savedTransaction);
    }

    // =========================================================
    // WITHDRAWAL
    // =========================================================

    @Transactional
    public TransactionResponse withdraw(
            Long userId,
            WithdrawalRequest request,
            String idempotencyKey
    ) {

        validateWithdrawalRequest(request);

        String normalizedKey = validateIdempotencyKey(idempotencyKey);

        // Lock the initiating customer.
        User initiator = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new UserNotFoundException(userId));

        String accountNumber = request.accountNumber().trim();

        // Generate the request fingerprint.
        String requestHash = requestHasher.hash(
                TransactionType.WITHDRAWAL,
                accountNumber,
                null,
                request.amount(),
                DEFAULT_CURRENCY,
                request.description()
        );

        // Check for an existing request.
        var existingTransaction =
                bankTransactionRepository
                        .findByInitiatedBy_IdAndIdempotencyKey(
                                userId,
                                normalizedKey
                        );

        if (existingTransaction.isPresent()) {

            BankTransaction existing = existingTransaction.get();

            if (!existing.getRequestHash().equals(requestHash)) {
                throw new IdempotencyConflictException(
                        "This idempotency key was already used for a different transaction."
                );
            }

            return TransactionResponse.from(existing);
        }

        // Lock the bank account before changing its balance.
        Account account = accountRepository
                .findByAccountNumberForUpdate(accountNumber)
                .orElseThrow(AccountNotFoundException::new);

        // Only the account owner can withdraw.
        if (!account.getUser().getId().equals(initiator.getId())) {
            throw new AccountNotFoundException();
        }

        String currency = account.getCurrency();

        if (!DEFAULT_CURRENCY.equals(currency)) {
            throw new IllegalArgumentException(
                    "This transaction currently supports INR accounts only."
            );
        }

        // Create the withdrawal transaction.
        BankTransaction transaction = new BankTransaction(
                UUID.randomUUID().toString(),
                normalizedKey,
                requestHash,
                initiator,
                TransactionType.WITHDRAWAL,
                request.amount(),
                currency,
                account,
                null,
                request.description()
        );

        BankTransaction savedTransaction =
                bankTransactionRepository.save(transaction);

        // Deduct the amount.
        // Rejects inactive accounts and insufficient balances.
        account.debit(savedTransaction.getAmount());

        // Retrieve the corresponding ledger accounts.
        LedgerAccount customerLedger =
                ledgerAccountService.getCustomerLedgerAccount(account.getId());

        LedgerAccount cashClearing =
                ledgerAccountService.getCashClearingAccount(currency);

        // Double-entry accounting:
        // Debit customer deposit liability.
        // Credit cash clearing.
        LedgerEntry debitEntry = new LedgerEntry(
                savedTransaction,
                customerLedger,
                1,
                LedgerSide.DEBIT,
                savedTransaction.getAmount()
        );

        LedgerEntry creditEntry = new LedgerEntry(
                savedTransaction,
                cashClearing,
                2,
                LedgerSide.CREDIT,
                savedTransaction.getAmount()
        );

        ledgerEntryRepository.saveAll(
                List.of(debitEntry, creditEntry)
        );

        // Complete after both ledger entries are created.
        savedTransaction.markCompleted();

        return TransactionResponse.from(savedTransaction);
    }

    // =========================================================
    // TRANSFER
    // =========================================================

    @Transactional
    public TransactionResponse transfer(
            Long userId,
            TransferRequest request,
            String idempotencyKey
    ) {

        validateTransferRequest(request);

        String normalizedKey = validateIdempotencyKey(idempotencyKey);

        // Lock the initiating customer.
        User initiator = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new UserNotFoundException(userId));

        String sourceNumber = request.sourceAccountNumber().trim();

        String destinationNumber =
                request.destinationAccountNumber().trim();

        // Generate a stable fingerprint for this transfer.
        String requestHash = requestHasher.hash(
                TransactionType.TRANSFER,
                sourceNumber,
                destinationNumber,
                request.amount(),
                DEFAULT_CURRENCY,
                request.description()
        );

        // Check whether this idempotency key was already used.
        var existingTransaction =
                bankTransactionRepository
                        .findByInitiatedBy_IdAndIdempotencyKey(
                                userId,
                                normalizedKey
                        );

        if (existingTransaction.isPresent()) {

            BankTransaction existing = existingTransaction.get();

            if (!existing.getRequestHash().equals(requestHash)) {
                throw new IdempotencyConflictException(
                        "This idempotency key was already used for a different transaction."
                );
            }

            return TransactionResponse.from(existing);
        }

        // Lock both accounts in ascending database ID order.
        List<Account> lockedAccounts =
                accountRepository.findAccountsForUpdateInIdOrder(
                        List.of(sourceNumber, destinationNumber)
                );

        if (lockedAccounts.size() != 2) {
            throw new AccountNotFoundException();
        }

        Account sourceAccount = lockedAccounts.stream()
                .filter(account ->
                        account.getAccountNumber().equals(sourceNumber))
                .findFirst()
                .orElseThrow(AccountNotFoundException::new);

        Account destinationAccount = lockedAccounts.stream()
                .filter(account ->
                        account.getAccountNumber().equals(destinationNumber))
                .findFirst()
                .orElseThrow(AccountNotFoundException::new);

        // Only the sender must own the source account.
        // The recipient can be another NexBank customer.
        if (!sourceAccount.getUser().getId().equals(initiator.getId())) {
            throw new AccountNotFoundException();
        }

        // Both accounts must support the same currency.
        if (!DEFAULT_CURRENCY.equals(sourceAccount.getCurrency())
                || !sourceAccount.getCurrency().equals(
                destinationAccount.getCurrency())) {

            throw new IllegalArgumentException(
                    "Both accounts must have the same supported currency (INR)."
            );
        }

        // Create the transfer transaction.
        BankTransaction transaction = new BankTransaction(
                UUID.randomUUID().toString(),
                normalizedKey,
                requestHash,
                initiator,
                TransactionType.TRANSFER,
                request.amount(),
                sourceAccount.getCurrency(),
                sourceAccount,
                destinationAccount,
                request.description()
        );

        BankTransaction savedTransaction =
                bankTransactionRepository.save(transaction);

        // Update both bank balances.
        // If either operation fails, the database transaction rolls back.
        sourceAccount.debit(savedTransaction.getAmount());

        destinationAccount.credit(savedTransaction.getAmount());

        // Retrieve both customer ledger accounts.
        LedgerAccount sourceLedger =
                ledgerAccountService.getCustomerLedgerAccount(
                        sourceAccount.getId()
                );

        LedgerAccount destinationLedger =
                ledgerAccountService.getCustomerLedgerAccount(
                        destinationAccount.getId()
                );

        // Double-entry accounting:
        // Debit sender's deposit liability.
        // Credit recipient's deposit liability.
        LedgerEntry debitEntry = new LedgerEntry(
                savedTransaction,
                sourceLedger,
                1,
                LedgerSide.DEBIT,
                savedTransaction.getAmount()
        );

        LedgerEntry creditEntry = new LedgerEntry(
                savedTransaction,
                destinationLedger,
                2,
                LedgerSide.CREDIT,
                savedTransaction.getAmount()
        );

        ledgerEntryRepository.saveAll(
                List.of(debitEntry, creditEntry)
        );

        // Complete after both ledger entries are created.
        savedTransaction.markCompleted();

        return TransactionResponse.from(savedTransaction);
    }

    // =========================================================
    // TRANSFER VALIDATION
    // =========================================================

    private void validateTransferRequest(TransferRequest request) {

        if (request == null) {
            throw new IllegalArgumentException(
                    "Transfer request is required."
            );
        }

        String source = request.sourceAccountNumber();

        String destination = request.destinationAccountNumber();

        if (source == null || !source.trim().matches("\\d{12}")) {
            throw new IllegalArgumentException(
                    "Source account number must contain exactly 12 digits."
            );
        }

        if (destination == null
                || !destination.trim().matches("\\d{12}")) {

            throw new IllegalArgumentException(
                    "Destination account number must contain exactly 12 digits."
            );
        }

        if (source.trim().equals(destination.trim())) {
            throw new IllegalArgumentException(
                    "Source and destination accounts must be different."
            );
        }

        BigDecimal amount = request.amount();

        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException(
                    "Transfer amount must be greater than zero."
            );
        }

        if (amount.scale() > 2
                || amount.precision() - amount.scale() > 17) {

            throw new IllegalArgumentException(
                    "Transfer amount exceeds the supported monetary precision."
            );
        }

        if (request.description() != null
                && request.description().length() > 255) {

            throw new IllegalArgumentException(
                    "Description cannot exceed 255 characters."
            );
        }
    }

    // =========================================================
    // WITHDRAWAL VALIDATION
    // =========================================================

    private void validateWithdrawalRequest(WithdrawalRequest request) {

        if (request == null) {
            throw new IllegalArgumentException(
                    "Withdrawal request is required."
            );
        }

        if (request.accountNumber() == null
                || request.accountNumber().isBlank()) {

            throw new IllegalArgumentException(
                    "Account number is required."
            );
        }

        BigDecimal amount = request.amount();

        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException(
                    "Withdrawal amount must be greater than zero."
            );
        }

        if (amount.scale() > 2
                || amount.precision() - amount.scale() > 17) {

            throw new IllegalArgumentException(
                    "Withdrawal amount exceeds the supported monetary precision."
            );
        }

        if (request.description() != null
                && request.description().length() > 255) {

            throw new IllegalArgumentException(
                    "Description cannot exceed 255 characters."
            );
        }
    }

    // =========================================================
    // DEPOSIT VALIDATION
    // =========================================================

    private void validateDepositRequest(DepositRequest request) {

        if (request == null) {
            throw new IllegalArgumentException(
                    "Deposit request is required."
            );
        }

        if (request.accountNumber() == null
                || request.accountNumber().isBlank()) {

            throw new IllegalArgumentException(
                    "Account number is required."
            );
        }

        BigDecimal amount = request.amount();

        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException(
                    "Deposit amount must be greater than zero."
            );
        }

        if (amount.scale() > 2
                || amount.precision() - amount.scale() > 17) {

            throw new IllegalArgumentException(
                    "Deposit amount exceeds the supported monetary precision."
            );
        }

        if (request.description() != null
                && request.description().length() > 255) {

            throw new IllegalArgumentException(
                    "Description cannot exceed 255 characters."
            );
        }
    }

    // =========================================================
    // IDEMPOTENCY KEY VALIDATION
    // =========================================================

    private String validateIdempotencyKey(String idempotencyKey) {

        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new IllegalArgumentException(
                    "Idempotency key is required."
            );
        }

        String normalizedKey = idempotencyKey.trim();

        if (normalizedKey.length() < 8
                || normalizedKey.length() > 64) {

            throw new IllegalArgumentException(
                    "Idempotency key must contain between 8 and 64 characters."
            );
        }

        return normalizedKey;
    }
}
