package com.payledger.api.ledger;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LedgerTransactionRepository extends JpaRepository<LedgerTransaction, UUID> {

    Optional<LedgerTransaction> findByCreatedByAndIdempotencyKey(UUID createdBy, String idempotencyKey);
}
