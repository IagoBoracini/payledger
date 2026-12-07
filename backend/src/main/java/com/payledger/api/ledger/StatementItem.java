package com.payledger.api.ledger;

import java.time.Instant;
import java.util.UUID;

public record StatementItem(
        UUID entryId,
        UUID transactionId,
        TransactionType type,
        EntryDirection direction,
        long amountCents,
        String description,
        UUID counterpartAccountId,
        Instant createdAt) {
}
