package com.payledger.api.ledger;

import com.payledger.api.account.Account;
import com.payledger.api.account.AccountNotFoundException;
import com.payledger.api.account.AccountRepository;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/transfers")
public class TransferController {

    private final AccountRepository accounts;
    private final LedgerService ledgerService;

    public TransferController(AccountRepository accounts, LedgerService ledgerService) {
        this.accounts = accounts;
        this.ledgerService = ledgerService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TransferResponse transfer(@AuthenticationPrincipal Jwt jwt,
                                     @Valid @RequestBody TransferRequest request) {
        UUID userId = UUID.fromString(jwt.getSubject());
        Account from = accounts.findByUserId(userId)
                .orElseThrow(() -> new AccountNotFoundException(userId));

        LedgerTransaction transaction = ledgerService.transfer(from.getId(), request.toAccountId(),
                request.amountCents(), userId, null, request.description());

        long balance = accounts.findById(from.getId()).orElseThrow().getBalanceCents();
        return new TransferResponse(transaction.getId(), balance);
    }
}
