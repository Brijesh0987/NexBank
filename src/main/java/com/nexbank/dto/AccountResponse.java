
package com.nexbank.dto;

import com.nexbank.entity.Account;
import com.nexbank.entity.AccountStatus;
import com.nexbank.entity.AccountType;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record AccountResponse(

        Long id,
        String accountNumber,
        Long userId,
        AccountType accountType,
        AccountStatus status,
        BigDecimal balance,
        String currency,
        LocalDateTime createdAt

) {

    public static AccountResponse from(Account account) {

        return new AccountResponse(
                account.getId(),
                account.getAccountNumber(),
                account.getUser().getId(),
                account.getAccountType(),
                account.getStatus(),
                account.getBalance(),
                account.getCurrency(),
                account.getCreatedAt()
        );
    }
}
