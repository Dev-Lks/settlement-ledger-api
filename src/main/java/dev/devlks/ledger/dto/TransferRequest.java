package dev.devlks.ledger.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record TransferRequest(
        @NotBlank(message = "Source account code is required")
        String sourceCode,

        @NotBlank(message = "Destination account code is required")
        String targetCode,

        @NotNull(message = "Amount is required")
        @DecimalMin(value = "0.01", message = "Amount must be greater than zero")
        @Digits(integer = 13, fraction = 2)
        BigDecimal amount,

        @NotBlank(message = "Reference is required")
        @Size(max = 120)
        String reference
) {
}
