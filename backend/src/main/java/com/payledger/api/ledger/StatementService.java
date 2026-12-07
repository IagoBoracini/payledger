package com.payledger.api.ledger;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StatementService {

    private final LedgerEntryRepository entries;
    private final LedgerTransactionRepository transactions;

    public StatementService(LedgerEntryRepository entries, LedgerTransactionRepository transactions) {
        this.entries = entries;
        this.transactions = transactions;
    }

    @Transactional(readOnly = true)
    public Page<StatementItem> statement(UUID accountId, Pageable pageable) {
        Page<LedgerEntry> page = entries.findByAccountIdOrderByCreatedAtDescIdDesc(accountId, pageable);
        if (page.isEmpty()) {
            return new PageImpl<>(List.of(), pageable, page.getTotalElements());
        }

        List<UUID> transactionIds = page.getContent().stream()
                .map(LedgerEntry::getTransactionId)
                .distinct()
                .toList();

        Map<UUID, LedgerTransaction> transactionById = transactions.findAllById(transactionIds).stream()
                .collect(Collectors.toMap(LedgerTransaction::getId, Function.identity()));

        Map<UUID, UUID> counterpartByTransaction = new HashMap<>();
        entries.findByTransactionIdIn(transactionIds).stream()
                .filter(entry -> !entry.getAccountId().equals(accountId))
                .forEach(entry -> counterpartByTransaction.put(entry.getTransactionId(), entry.getAccountId()));

        return page.map(entry -> {
            LedgerTransaction transaction = transactionById.get(entry.getTransactionId());
            UUID counterpart = transaction.getType() == TransactionType.DEPOSIT
                    ? null
                    : counterpartByTransaction.get(entry.getTransactionId());
            return new StatementItem(entry.getId(), transaction.getId(), transaction.getType(),
                    entry.getDirection(), entry.getAmountCents(), transaction.getDescription(),
                    counterpart, entry.getCreatedAt());
        });
    }
}
