package com.payledger.api.account;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "accounts")
public class Account {

    @Id
    private UUID id;

    @Column(name = "user_id")
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AccountType type;

    @Column(name = "balance_cents", nullable = false)
    private long balanceCents;

    @Version
    private Long version;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Account() {
    }

    private Account(UUID userId, AccountType type) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.type = type;
        this.balanceCents = 0;
        this.createdAt = Instant.now();
    }

    public static Account forUser(UUID userId) {
        return new Account(userId, AccountType.USER);
    }

    public static Account system() {
        return new Account(null, AccountType.SYSTEM);
    }

    public void credit(long amountCents) {
        this.balanceCents += amountCents;
    }

    public void debit(long amountCents) {
        if (type == AccountType.USER && balanceCents < amountCents) {
            throw new InsufficientFundsException(id);
        }
        this.balanceCents -= amountCents;
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public AccountType getType() { return type; }
    public long getBalanceCents() { return balanceCents; }
    public Long getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }
}
