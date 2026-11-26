package dev.devlks.ledger.service;

import dev.devlks.ledger.dto.AccountResponse;
import dev.devlks.ledger.dto.CreateAccountRequest;
import dev.devlks.ledger.dto.LedgerEntryResponse;
import dev.devlks.ledger.dto.PostEntryRequest;
import dev.devlks.ledger.dto.TransferRequest;
import dev.devlks.ledger.dto.TransferResponse;
import dev.devlks.ledger.exception.BusinessRuleException;
import dev.devlks.ledger.exception.DuplicateResourceException;
import dev.devlks.ledger.exception.ResourceNotFoundException;
import dev.devlks.ledger.model.EntryType;
import dev.devlks.ledger.model.LedgerAccount;
import dev.devlks.ledger.model.LedgerEntry;
import dev.devlks.ledger.repository.LedgerAccountRepository;
import dev.devlks.ledger.repository.LedgerEntryRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/**
 * Core financial ledger engine enforcing idempotent postings, atomic transfers, and balance integrity.
 */
@Service
public class LedgerService {

    private final LedgerAccountRepository accountRepository;
    private final LedgerEntryRepository entryRepository;

    public LedgerService(LedgerAccountRepository accountRepository, LedgerEntryRepository entryRepository) {
        this.accountRepository = accountRepository;
        this.entryRepository = entryRepository;
    }

    @Transactional
    public AccountResponse createAccount(CreateAccountRequest req) {
        String code = req.code().trim().toUpperCase();
        if (accountRepository.existsByCode(code)) {
            throw new DuplicateResourceException("Account code already exists: " + code);
        }
        LedgerAccount saved = accountRepository.save(LedgerAccount.builder()
                .code(code)
                .ownerName(req.ownerName().trim())
                .currency(req.currency().trim().toUpperCase())
                .balance(BigDecimal.ZERO)
                .build());
        return AccountResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public List<AccountResponse> listAccounts() {
        return accountRepository.findAll().stream().map(AccountResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public AccountResponse getAccount(String code) {
        LedgerAccount account = accountRepository.findByCode(code.trim().toUpperCase())
                .orElseThrow(() -> new ResourceNotFoundException("Account not found: " + code));
        return AccountResponse.from(account);
    }

    @Transactional(readOnly = true)
    public Page<LedgerEntryResponse> listEntries(String accountCode, Pageable pageable) {
        String code = accountCode.trim().toUpperCase();
        if (!accountRepository.existsByCode(code)) {
            throw new ResourceNotFoundException("Account not found: " + code);
        }
        return entryRepository.findByAccountCodeOrderByCreatedAtDescIdDesc(code, pageable)
                .map(LedgerEntryResponse::from);
    }

    @Transactional(readOnly = true)
    public String exportStatementCsv(String accountCode) {
        String code = accountCode.trim().toUpperCase();
        if (!accountRepository.existsByCode(code)) {
            throw new ResourceNotFoundException("Account not found: " + code);
        }
        StringBuilder csv = new StringBuilder("id,account_code,entry_type,amount,balance_after,reference,idempotency_key,created_by,created_at\n");
        for (LedgerEntry entry : entryRepository.findByAccountCodeOrderByCreatedAtDescIdDesc(code)) {
            csv.append(entry.getId()).append(',')
                    .append(entry.getAccount().getCode()).append(',')
                    .append(entry.getEntryType()).append(',')
                    .append(entry.getAmount()).append(',')
                    .append(entry.getBalanceAfter()).append(',')
                    .append(escapeCsv(entry.getReference())).append(',')
                    .append(escapeCsv(entry.getIdempotencyKey())).append(',')
                    .append(escapeCsv(entry.getCreatedBy())).append(',')
                    .append(entry.getCreatedAt()).append('\n');
        }
        return csv.toString();
    }

    @Transactional
    public LedgerEntryResponse postEntry(
            String accountCode,
            String idempotencyKey,
            PostEntryRequest req,
            String actorUsername
    ) {
        String key = normalizeIdempotencyKey(idempotencyKey);
        Optional<LedgerEntry> existing = entryRepository.findByIdempotencyKey(key);
        if (existing.isPresent()) {
            return LedgerEntryResponse.from(existing.get());
        }

        LedgerAccount account = accountRepository.findByCodeForUpdate(accountCode.trim().toUpperCase())
                .orElseThrow(() -> new ResourceNotFoundException("Account not found: " + accountCode));

        LedgerEntry entry = applyEntry(account, req.entryType(), req.amount(), req.reference().trim(), key, actorUsername);
        return LedgerEntryResponse.from(entry);
    }

    @Transactional
    public TransferResponse transfer(String idempotencyKey, TransferRequest req, String actorUsername) {
        String baseKey = normalizeIdempotencyKey(idempotencyKey);
        String debitKey = baseKey + ":DEBIT";
        String creditKey = baseKey + ":CREDIT";

        Optional<LedgerEntry> existingDebit = entryRepository.findByIdempotencyKey(debitKey);
        Optional<LedgerEntry> existingCredit = entryRepository.findByIdempotencyKey(creditKey);
        if (existingDebit.isPresent() && existingCredit.isPresent()) {
            return new TransferResponse(
                    LedgerEntryResponse.from(existingDebit.get()),
                    LedgerEntryResponse.from(existingCredit.get())
            );
        }

        String sourceCode = req.sourceCode().trim().toUpperCase();
        String targetCode = req.targetCode().trim().toUpperCase();
        if (sourceCode.equals(targetCode)) {
            throw new BusinessRuleException("Source and target accounts must differ");
        }

        // Lock in deterministic alphabetical order to prevent deadlocks under concurrent transfers.
        String firstCode = sourceCode.compareTo(targetCode) < 0 ? sourceCode : targetCode;
        String secondCode = sourceCode.compareTo(targetCode) < 0 ? targetCode : sourceCode;

        LedgerAccount first = accountRepository.findByCodeForUpdate(firstCode)
                .orElseThrow(() -> new ResourceNotFoundException("Account not found: " + firstCode));
        LedgerAccount second = accountRepository.findByCodeForUpdate(secondCode)
                .orElseThrow(() -> new ResourceNotFoundException("Account not found: " + secondCode));

        LedgerAccount source = sourceCode.equals(firstCode) ? first : second;
        LedgerAccount target = targetCode.equals(firstCode) ? first : second;

        if (!source.getCurrency().equals(target.getCurrency())) {
            throw new BusinessRuleException("Cross-currency transfers are not supported (" + source.getCurrency() + " -> " + target.getCurrency() + ")");
        }

        String ref = req.reference().trim();
        LedgerEntry debitEntry = applyEntry(source, EntryType.DEBIT, req.amount(), ref, debitKey, actorUsername);
        LedgerEntry creditEntry = applyEntry(target, EntryType.CREDIT, req.amount(), ref, creditKey, actorUsername);
        return new TransferResponse(LedgerEntryResponse.from(debitEntry), LedgerEntryResponse.from(creditEntry));
    }

    private LedgerEntry applyEntry(
            LedgerAccount account,
            EntryType type,
            BigDecimal amount,
            String reference,
            String idempotencyKey,
            String actorUsername
    ) {
        BigDecimal nextBalance = type == EntryType.CREDIT
                ? account.getBalance().add(amount)
                : account.getBalance().subtract(amount);

        if (nextBalance.compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessRuleException("Insufficient balance on account " + account.getCode());
        }

        account.setBalance(nextBalance);
        accountRepository.save(account);

        LedgerEntry entry = LedgerEntry.builder()
                .account(account)
                .entryType(type)
                .amount(amount)
                .balanceAfter(nextBalance)
                .reference(reference)
                .idempotencyKey(idempotencyKey)
                .createdBy(actorUsername)
                .build();
        return entryRepository.save(entry);
    }

    private String normalizeIdempotencyKey(String key) {
        if (key == null || key.isBlank()) {
            throw new BusinessRuleException("Idempotency-Key header is required");
        }
        String trimmed = key.trim();
        if (trimmed.length() > 90) {
            throw new BusinessRuleException("Idempotency-Key must be at most 90 characters");
        }
        return trimmed;
    }

    private String escapeCsv(String value) {
        if (value == null) {
            return "";
        }
        String escaped = value.replace("\"", "\"\"");
        return '"' + escaped + '"';
    }
}
