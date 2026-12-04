
package com.nexbank.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record TransferRequest(

        @NotBlank(message = "Source account number is required")
        @Pattern(
                regexp = "\\d{12}",
                message = "Source account number must contain exactly 12 digits"
        )
        String sourceAccountNumber,

        @NotBlank(message = "Destination account number is required")
        @Pattern(
                regexp = "\\d{12}",
                message = "Destination account number must contain exactly 12 digits"
        )
        String destinationAccountNumber,

        @NotNull(message = "Amount is required")
        @DecimalMin(
                value = "0.01",
                message = "Transfer amount must be greater than zero"
        )
        @Digits(
                integer = 17,
                fraction = 2,
                message = "Amount must have at most 17 integer digits and 2 decimal places"
        )
        BigDecimal amount,

        @Size(max = 255, message = "Description cannot exceed 255 characters")
        String description

) {
}
