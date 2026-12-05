
package com.nexbank.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record FraudInvestigationRequest(

        @NotBlank(message = "Investigation notes are required.")
        @Size(
                max = 1000,
                message = "Investigation notes cannot exceed 1000 characters."
        )
        String notes

) {
}
