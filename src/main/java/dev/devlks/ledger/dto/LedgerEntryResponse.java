package dev.devlks.ledger.dto;

import dev.devlks.ledger.model.EntryType;
import dev.devlks.ledger.model.LedgerEntry;

import java.math.BigDecimal;
import java.time.Instant;

public record LedgerEntryResponse(
        Long id,
        String accountCode,
        EntryType entryType,
        BigDecimal amount,
        BigDecimal balanceAfter,
        String reference,
        String idempotencyKey,
        String createdBy,
        Instant createdAt
) {
    public static LedgerEntryResponse from(LedgerEntry entry) {
        return new LedgerEntryResponse(
                entry.getId(),
                entry.getAccount().getCode(),
                entry.getEntryType(),
                entry.getAmount(),
                entry.getBalanceAfter(),
                entry.getReference(),
                entry.getIdempotencyKey(),
                entry.getCreatedBy(),
                entry.getCreatedAt()
        );
    }
}
