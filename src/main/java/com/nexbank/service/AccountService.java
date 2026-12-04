
package com.nexbank.service;

import com.nexbank.dto.AccountResponse;
import com.nexbank.dto.CreateAccountRequest;
import com.nexbank.entity.Account;
import com.nexbank.entity.User;
import com.nexbank.exception.AccountNotFoundException;
import com.nexbank.exception.UserNotFoundException;
import com.nexbank.repository.AccountRepository;
import com.nexbank.repository.UserRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class AccountService {

    private final AccountRepository accountRepository;
    private final UserRepository userRepository;
    private final AccountNumberGenerator accountNumberGenerator;
    private final LedgerAccountService ledgerAccountService;

    public AccountService(
            AccountRepository accountRepository,
            UserRepository userRepository,
            AccountNumberGenerator accountNumberGenerator,
            LedgerAccountService ledgerAccountService) {

        this.accountRepository = accountRepository;
        this.userRepository = userRepository;
        this.accountNumberGenerator = accountNumberGenerator;
        this.ledgerAccountService = ledgerAccountService;
    }

    // Open a new account for an existing customer
    @Transactional
    public AccountResponse openAccount(
            Long userId,
            CreateAccountRequest request) {

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new UserNotFoundException(userId));

        String accountNumber =
                accountNumberGenerator.generateUniqueAccountNumber();

        Account account = new Account(
                accountNumber,
                user,
                request.accountType()
        );

        Account savedAccount = accountRepository.save(account);
        ledgerAccountService.createCustomerLedgerAccount(savedAccount);

        return AccountResponse.from(savedAccount);
    }

    // Retrieve all accounts belonging to a customer
    @Transactional(readOnly = true)
    public List<AccountResponse> getAccountsByUserId(Long userId) {

        if (!userRepository.existsById(userId)) {
            throw new UserNotFoundException(userId);
        }

        return accountRepository.findAllByUser_Id(userId)
                .stream()
                .map(AccountResponse::from)
                .toList();
    }

    // Retrieve an account only when it belongs to the requested customer
    @Transactional(readOnly = true)
    public AccountResponse getAccountByNumber(
            Long userId,
            String accountNumber) {

        Account account = accountRepository
                .findByAccountNumber(accountNumber)
                .orElseThrow(AccountNotFoundException::new);

        if (!account.getUser().getId().equals(userId)) {
            throw new AccountNotFoundException();
        }

        return AccountResponse.from(account);
    }
}
