package com.payledger.api.ledger;

import com.payledger.api.account.AccountNotFoundException;
import com.payledger.api.account.AccountRepository;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/transfers")
public class TransferController {

    private final AccountRepository accounts;
    private final TransferService transferService;

    public TransferController(AccountRepository accounts, TransferService transferService) {
        this.accounts = accounts;
        this.transferService = transferService;
    }

    @PostMapping
    public ResponseEntity<TransferResponse> transfer(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody TransferRequest request) {
        UUID userId = UUID.fromString(jwt.getSubject());

        TransferService.Outcome outcome = transferService.transfer(userId, request.toAccountId(),
                request.amountCents(), request.description(), idempotencyKey);

        long balance = accounts.findByUserId(userId)
                .orElseThrow(() -> new AccountNotFoundException(userId))
                .getBalanceCents();
        HttpStatus status = outcome.replayed() ? HttpStatus.OK : HttpStatus.CREATED;
        return ResponseEntity.status(status)
                .body(new TransferResponse(outcome.transaction().getId(), balance));
    }
}
