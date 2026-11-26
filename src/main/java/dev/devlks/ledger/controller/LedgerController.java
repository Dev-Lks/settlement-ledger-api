package dev.devlks.ledger.controller;

import dev.devlks.ledger.dto.AccountResponse;
import dev.devlks.ledger.dto.CreateAccountRequest;
import dev.devlks.ledger.dto.LedgerEntryResponse;
import dev.devlks.ledger.dto.PostEntryRequest;
import dev.devlks.ledger.dto.TransferRequest;
import dev.devlks.ledger.dto.TransferResponse;
import dev.devlks.ledger.service.LedgerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api")
@Tag(name = "Ledger", description = "Accounts, idempotent entries, atomic transfers and CSV audit statements")
public class LedgerController {

    private final LedgerService ledgerService;

    public LedgerController(LedgerService ledgerService) {
        this.ledgerService = ledgerService;
    }

    @PostMapping("/accounts")
    @Operation(summary = "Create a new ledger account (ADMIN only)")
    public ResponseEntity<AccountResponse> createAccount(@Valid @RequestBody CreateAccountRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ledgerService.createAccount(request));
    }

    @GetMapping("/accounts")
    @Operation(summary = "List all ledger accounts")
    public List<AccountResponse> listAccounts() {
        return ledgerService.listAccounts();
    }

    @GetMapping("/accounts/{code}")
    @Operation(summary = "Get account details by code")
    public AccountResponse getAccount(@PathVariable String code) {
        return ledgerService.getAccount(code);
    }

    @PostMapping("/accounts/{code}/entries")
    @Operation(summary = "Post a credit or debit entry with Idempotency-Key")
    public ResponseEntity<LedgerEntryResponse> postEntry(
            @PathVariable String code,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody PostEntryRequest request,
            Authentication authentication
    ) {
        LedgerEntryResponse entry = ledgerService.postEntry(code, idempotencyKey, request, authentication.getName());
        return ResponseEntity.status(HttpStatus.CREATED).body(entry);
    }

    @GetMapping("/accounts/{code}/entries")
    @Operation(summary = "List paginated ledger entries for an account")
    public Page<LedgerEntryResponse> listEntries(
            @PathVariable String code,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return ledgerService.listEntries(code, pageable);
    }

    @GetMapping(value = "/accounts/{code}/statement.csv", produces = "text/csv")
    @Operation(summary = "Export account audit statement as CSV")
    public ResponseEntity<String> exportStatement(@PathVariable String code) {
        String csv = ledgerService.exportStatementCsv(code);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"statement-" + code.toUpperCase() + ".csv\"")
                .contentType(MediaType.parseMediaType("text/csv"))
                .body(csv);
    }

    @PostMapping("/transfers")
    @Operation(summary = "Execute an atomic, idempotent transfer between two accounts")
    public ResponseEntity<TransferResponse> transfer(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody TransferRequest request,
            Authentication authentication
    ) {
        TransferResponse result = ledgerService.transfer(idempotencyKey, request, authentication.getName());
        return ResponseEntity.status(HttpStatus.CREATED).body(result);
    }
}
