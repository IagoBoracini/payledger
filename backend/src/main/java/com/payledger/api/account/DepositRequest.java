package com.payledger.api.account;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;

public record DepositRequest(
        @Positive @Max(10_000_000L) long amountCents) {
}
