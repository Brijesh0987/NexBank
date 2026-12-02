
package com.nexbank.dto;

import com.nexbank.entity.AccountType;
import jakarta.validation.constraints.NotNull;

public record CreateAccountRequest(

        @NotNull(message = "Account type is required")
        AccountType accountType

) {
}
