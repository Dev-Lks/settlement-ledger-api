package dev.devlks.ledger.dto;

import dev.devlks.ledger.model.LedgerAccount;

import java.math.BigDecimal;
import java.time.Instant;

public record AccountResponse(
        Long id,
        String code,
        String ownerName,
        String currency,
        BigDecimal balance,
        Instant updatedAt
) {
    public static AccountResponse from(LedgerAccount account) {
        return new AccountResponse(
                account.getId(),
                account.getCode(),
                account.getOwnerName(),
                account.getCurrency(),
                account.getBalance(),
                account.getUpdatedAt()
        );
    }
}
