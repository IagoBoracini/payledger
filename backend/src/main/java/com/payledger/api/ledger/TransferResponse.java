package com.payledger.api.ledger;

import java.util.UUID;

public record TransferResponse(UUID transactionId, long balanceCents) {
}
