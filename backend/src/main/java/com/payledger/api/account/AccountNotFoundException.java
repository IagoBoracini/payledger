package com.payledger.api.account;

import java.util.UUID;

public class AccountNotFoundException extends RuntimeException {

    public AccountNotFoundException(UUID accountId) {
        super("Conta nao encontrada: " + accountId);
    }
}
