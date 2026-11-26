package dev.devlks.ledger.repository;

import dev.devlks.ledger.model.LedgerEntry;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface LedgerEntryRepository extends JpaRepository<LedgerEntry, Long> {
    Optional<LedgerEntry> findByIdempotencyKey(String idempotencyKey);
    Page<LedgerEntry> findByAccountCodeOrderByCreatedAtDescIdDesc(String accountCode, Pageable pageable);
    List<LedgerEntry> findByAccountCodeOrderByCreatedAtDescIdDesc(String accountCode);
}
