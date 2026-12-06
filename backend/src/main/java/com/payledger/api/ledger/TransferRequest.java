package com.payledger.api.ledger;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record TransferRequest(
        @NotNull UUID toAccountId,
        @Positive @Max(10_000_000L) long amountCents,
        @Size(max = 140) String description) {
}
