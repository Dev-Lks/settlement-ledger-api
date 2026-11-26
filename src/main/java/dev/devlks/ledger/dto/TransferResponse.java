package dev.devlks.ledger.dto;

public record TransferResponse(
        LedgerEntryResponse debitEntry,
        LedgerEntryResponse creditEntry
) {
}
