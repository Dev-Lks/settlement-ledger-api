package dev.devlks.ledger.dto;

import java.time.Instant;
import java.util.Map;

public record ApiError(
        int status,
        String message,
        Map<String, String> details,
        Instant timestamp
) {
}
