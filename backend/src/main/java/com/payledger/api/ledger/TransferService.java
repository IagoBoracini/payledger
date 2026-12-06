package com.payledger.api.ledger;

import com.payledger.api.account.Account;
import com.payledger.api.account.AccountNotFoundException;
import com.payledger.api.account.AccountRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;

@Service
public class TransferService {

    private static final int MAX_ATTEMPTS = 3;

    public record Outcome(LedgerTransaction transaction, boolean replayed) {
    }

    private final AccountRepository accounts;
    private final LedgerService ledgerService;
    private final LedgerTransactionRepository transactions;
    private final LedgerEntryRepository entries;

    public TransferService(AccountRepository accounts, LedgerService ledgerService,
                           LedgerTransactionRepository transactions, LedgerEntryRepository entries) {
        this.accounts = accounts;
        this.ledgerService = ledgerService;
        this.transactions = transactions;
        this.entries = entries;
    }

    public Outcome transfer(UUID userId, UUID toAccountId, long amountCents,
                            String description, String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > 100) {
            throw new IllegalArgumentException("Idempotency-Key invalida");
        }
        Account from = accounts.findByUserId(userId)
                .orElseThrow(() -> new AccountNotFoundException(userId));

        Optional<LedgerTransaction> existing =
                transactions.findByCreatedByAndIdempotencyKey(userId, idempotencyKey);
        if (existing.isPresent()) {
            return replay(existing.get(), from.getId(), toAccountId, amountCents);
        }

        for (int attempt = 1; ; attempt++) {
            try {
                LedgerTransaction transaction = ledgerService.transfer(from.getId(), toAccountId,
                        amountCents, userId, idempotencyKey, description);
                return new Outcome(transaction, false);
            } catch (DataIntegrityViolationException e) {
                LedgerTransaction transaction = transactions
                        .findByCreatedByAndIdempotencyKey(userId, idempotencyKey)
                        .orElseThrow(() -> e);
                return replay(transaction, from.getId(), toAccountId, amountCents);
            } catch (ObjectOptimisticLockingFailureException e) {
                if (attempt >= MAX_ATTEMPTS) {
                    throw e;
                }
            }
        }
    }

    private Outcome replay(LedgerTransaction transaction, UUID fromId, UUID toId, long amountCents) {
        List<LedgerEntry> list = entries.findByTransactionId(transaction.getId());
        boolean debitMatches = list.stream().anyMatch(e ->
                e.getDirection() == EntryDirection.DEBIT
                        && e.getAccountId().equals(fromId)
                        && e.getAmountCents() == amountCents);
        boolean creditMatches = list.stream().anyMatch(e ->
                e.getDirection() == EntryDirection.CREDIT
                        && e.getAccountId().equals(toId)
                        && e.getAmountCents() == amountCents);
        if (!debitMatches || !creditMatches) {
            throw new IdempotencyConflictException();
        }
        return new Outcome(transaction, true);
    }
}
