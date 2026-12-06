package com.payledger.api.account;

import java.util.UUID;

public record AccountResponse(UUID accountId, long balanceCents) {
}
