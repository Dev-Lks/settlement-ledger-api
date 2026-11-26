package dev.devlks.ledger.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateAccountRequest(
        @NotBlank(message = "Account code is required")
        @Pattern(regexp = "^[A-Z0-9_-]{3,40}$", message = "Code must contain 3-40 uppercase letters, digits, _ or -")
        String code,

        @NotBlank(message = "Owner name is required")
        @Size(max = 120)
        String ownerName,

        @NotBlank(message = "Currency is required")
        @Pattern(regexp = "^[A-Z]{3}$", message = "Currency must be a 3-letter ISO code (e.g. BRL, USD)")
        String currency
) {
}
