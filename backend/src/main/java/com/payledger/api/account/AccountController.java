package com.payledger.api.account;

import com.payledger.api.ledger.LedgerService;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/accounts")
public class AccountController {

    private final AccountRepository accounts;
    private final LedgerService ledgerService;

    public AccountController(AccountRepository accounts, LedgerService ledgerService) {
        this.accounts = accounts;
        this.ledgerService = ledgerService;
    }

    @GetMapping("/me")
    public AccountResponse me(@AuthenticationPrincipal Jwt jwt) {
        return toResponse(myAccount(jwt));
    }

    @PostMapping("/me/deposit")
    @ResponseStatus(HttpStatus.CREATED)
    public AccountResponse deposit(@AuthenticationPrincipal Jwt jwt,
                                   @Valid @RequestBody DepositRequest request) {
        Account account = myAccount(jwt);
        UUID userId = UUID.fromString(jwt.getSubject());
        ledgerService.deposit(account.getId(), request.amountCents(), userId, null, "Deposito");
        return toResponse(accounts.findById(account.getId()).orElseThrow());
    }

    private Account myAccount(Jwt jwt) {
        UUID userId = UUID.fromString(jwt.getSubject());
        return accounts.findByUserId(userId).orElseThrow(() -> new AccountNotFoundException(userId));
    }

    private AccountResponse toResponse(Account account) {
        return new AccountResponse(account.getId(), account.getBalanceCents());
    }
}
