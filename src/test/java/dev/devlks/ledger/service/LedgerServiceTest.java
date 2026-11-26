package dev.devlks.ledger.service;

import dev.devlks.ledger.dto.LedgerEntryResponse;
import dev.devlks.ledger.dto.PostEntryRequest;
import dev.devlks.ledger.dto.TransferRequest;
import dev.devlks.ledger.dto.TransferResponse;
import dev.devlks.ledger.exception.BusinessRuleException;
import dev.devlks.ledger.model.EntryType;
import dev.devlks.ledger.model.LedgerAccount;
import dev.devlks.ledger.model.LedgerEntry;
import dev.devlks.ledger.repository.LedgerAccountRepository;
import dev.devlks.ledger.repository.LedgerEntryRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LedgerServiceTest {

    @Mock
    private LedgerAccountRepository accountRepository;

    @Mock
    private LedgerEntryRepository entryRepository;

    @InjectMocks
    private LedgerService ledgerService;

    @Test
    void postEntryShouldReturnExistingEntryOnDuplicateIdempotencyKey() {
        LedgerAccount account = LedgerAccount.builder()
                .id(1L).code("CASH-BRL").ownerName("Treasury").currency("BRL").balance(new BigDecimal("500.00"))
                .build();
        LedgerEntry existing = LedgerEntry.builder()
                .id(10L).account(account).entryType(EntryType.CREDIT)
                .amount(new BigDecimal("500.00")).balanceAfter(new BigDecimal("500.00"))
                .reference("Initial deposit").idempotencyKey("idem-1").createdBy("admin")
                .build();

        when(entryRepository.findByIdempotencyKey("idem-1")).thenReturn(Optional.of(existing));

        LedgerEntryResponse res = ledgerService.postEntry(
                "CASH-BRL",
                "idem-1",
                new PostEntryRequest(EntryType.CREDIT, new BigDecimal("500.00"), "Initial deposit"),
                "admin"
        );

        assertThat(res.id()).isEqualTo(10L);
        assertThat(res.balanceAfter()).isEqualByComparingTo("500.00");
        verify(accountRepository, never()).save(any());
    }

    @Test
    void postEntryShouldRejectInsufficientFunds() {
        LedgerAccount account = LedgerAccount.builder()
                .id(1L).code("AGENT-01").ownerName("Agent").currency("BRL").balance(new BigDecimal("100.00"))
                .build();

        when(entryRepository.findByIdempotencyKey("idem-2")).thenReturn(Optional.empty());
        when(accountRepository.findByCodeForUpdate("AGENT-01")).thenReturn(Optional.of(account));

        assertThatThrownBy(() -> ledgerService.postEntry(
                "AGENT-01",
                "idem-2",
                new PostEntryRequest(EntryType.DEBIT, new BigDecimal("250.00"), "Payout"),
                "operator"
        ))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Insufficient balance");
    }

    @Test
    void transferShouldDebitSourceAndCreditTargetAtomically() {
        LedgerAccount source = LedgerAccount.builder()
                .id(1L).code("ACC-A").ownerName("House").currency("BRL").balance(new BigDecimal("1000.00"))
                .build();
        LedgerAccount target = LedgerAccount.builder()
                .id(2L).code("ACC-B").ownerName("Agent").currency("BRL").balance(new BigDecimal("200.00"))
                .build();

        when(entryRepository.findByIdempotencyKey("tx-1:DEBIT")).thenReturn(Optional.empty());
        when(entryRepository.findByIdempotencyKey("tx-1:CREDIT")).thenReturn(Optional.empty());
        when(accountRepository.findByCodeForUpdate("ACC-A")).thenReturn(Optional.of(source));
        when(accountRepository.findByCodeForUpdate("ACC-B")).thenReturn(Optional.of(target));
        when(entryRepository.save(any(LedgerEntry.class))).thenAnswer(inv -> {
            LedgerEntry e = inv.getArgument(0);
            e.setId(e.getEntryType() == EntryType.DEBIT ? 100L : 101L);
            return e;
        });

        TransferResponse response = ledgerService.transfer(
                "tx-1",
                new TransferRequest("ACC-A", "ACC-B", new BigDecimal("350.00"), "Weekly settlement"),
                "admin"
        );

        assertThat(response.debitEntry().balanceAfter()).isEqualByComparingTo("650.00");
        assertThat(response.creditEntry().balanceAfter()).isEqualByComparingTo("550.00");
        assertThat(source.getBalance()).isEqualByComparingTo("650.00");
        assertThat(target.getBalance()).isEqualByComparingTo("550.00");
    }
}
