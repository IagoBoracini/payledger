package com.payledger.api.ledger;

public class IdempotencyConflictException extends RuntimeException {

    public IdempotencyConflictException() {
        super("Idempotency-Key ja usada com dados diferentes");
    }
}
