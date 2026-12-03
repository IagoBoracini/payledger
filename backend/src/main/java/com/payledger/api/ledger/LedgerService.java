package com.payledger.api.ledger;

import com.payledger.api.account.Account;
import com.payledger.api.account.AccountNotFoundException;
import com.payledger.api.account.AccountRepository;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LedgerService {

    public static final UUID SYSTEM_ACCOUNT_ID =
            UUID.fromString("00000000-0000-0000-0000-000000000001");

    private final AccountRepository accounts;
    private final LedgerTransactionRepository transactions;
    private final LedgerEntryRepository entries;

    public LedgerService(AccountRepository accounts,
                         LedgerTransactionRepository transactions,
                         LedgerEntryRepository entries) {
        this.accounts = accounts;
        this.transactions = transactions;
        this.entries = entries;
    }

    @Transactional
    public LedgerTransaction deposit(UUID accountId, long amountCents, UUID createdBy,
                                     String idempotencyKey, String description) {
        requirePositive(amountCents);
        Account system = findAccount(SYSTEM_ACCOUNT_ID);
        Account target = findAccount(accountId);
        return post(TransactionType.DEPOSIT, createdBy, idempotencyKey, description,
                system, target, amountCents);
    }

    @Transactional
    public LedgerTransaction transfer(UUID fromAccountId, UUID toAccountId, long amountCents,
                                      UUID createdBy, String idempotencyKey, String description) {
        requirePositive(amountCents);
        if (fromAccountId.equals(toAccountId)) {
            throw new IllegalArgumentException("Origem e destino devem ser contas diferentes");
        }
        Account from = findAccount(fromAccountId);
        Account to = findAccount(toAccountId);
        return post(TransactionType.TRANSFER, createdBy, idempotencyKey, description,
                from, to, amountCents);
    }

    private LedgerTransaction post(TransactionType type, UUID createdBy, String idempotencyKey,
                                   String description, Account from, Account to, long amountCents) {
        from.debit(amountCents);
        to.credit(amountCents);

        LedgerTransaction transaction = transactions.save(
                new LedgerTransaction(type, createdBy, idempotencyKey, description));
        entries.save(new LedgerEntry(transaction.getId(), from.getId(),
                EntryDirection.DEBIT, amountCents));
        entries.save(new LedgerEntry(transaction.getId(), to.getId(),
                EntryDirection.CREDIT, amountCents));
        return transaction;
    }

    private Account findAccount(UUID id) {
        return accounts.findById(id).orElseThrow(() -> new AccountNotFoundException(id));
    }

    private void requirePositive(long amountCents) {
        if (amountCents <= 0) {
            throw new IllegalArgumentException("O valor deve ser maior que zero");
        }
    }
}
