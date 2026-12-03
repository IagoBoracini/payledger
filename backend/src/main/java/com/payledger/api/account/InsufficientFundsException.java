package com.payledger.api.account;

import java.util.UUID;

public class InsufficientFundsException extends RuntimeException {

    public InsufficientFundsException(UUID accountId) {
        super("Saldo insuficiente na conta " + accountId);
    }
}
