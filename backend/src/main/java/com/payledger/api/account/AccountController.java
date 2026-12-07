package com.payledger.api.account;

import com.payledger.api.ledger.LedgerService;
import com.payledger.api.ledger.StatementItem;
import com.payledger.api.ledger.StatementService;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.web.PagedModel;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/accounts")
public class AccountController {

    private static final int MAX_PAGE_SIZE = 100;

    private final AccountRepository accounts;
    private final LedgerService ledgerService;
    private final StatementService statementService;

    public AccountController(AccountRepository accounts, LedgerService ledgerService,
                             StatementService statementService) {
        this.accounts = accounts;
        this.ledgerService = ledgerService;
        this.statementService = statementService;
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

    @GetMapping("/me/statement")
    public PagedModel<StatementItem> statement(@AuthenticationPrincipal Jwt jwt,
                                               @RequestParam(defaultValue = "0") int page,
                                               @RequestParam(defaultValue = "20") int size) {
        Account account = myAccount(jwt);
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE));
        return new PagedModel<>(statementService.statement(account.getId(), pageable));
    }

    private Account myAccount(Jwt jwt) {
        UUID userId = UUID.fromString(jwt.getSubject());
        return accounts.findByUserId(userId).orElseThrow(() -> new AccountNotFoundException(userId));
    }

    private AccountResponse toResponse(Account account) {
        return new AccountResponse(account.getId(), account.getBalanceCents());
    }
}
