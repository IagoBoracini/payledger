package com.payledger.api.ledger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.payledger.api.TestcontainersConfiguration;
import com.payledger.api.account.Account;
import com.payledger.api.account.AccountRepository;
import com.payledger.api.account.InsufficientFundsException;
import com.payledger.api.user.User;
import com.payledger.api.user.UserRepository;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class LedgerServiceIntegrationTest {

    @Autowired
    private LedgerService ledgerService;

    @Autowired
    private AccountRepository accounts;

    @Autowired
    private UserRepository users;

    @Autowired
    private LedgerEntryRepository entries;

    private Account newUserAccount() {
        String cpf = String.valueOf(
                ThreadLocalRandom.current().nextLong(10_000_000_000L, 100_000_000_000L));
        User user = users.save(new User("Usuario Teste", UUID.randomUUID() + "@teste.com", cpf, "hash"));
        return accounts.save(Account.forUser(user.getId()));
    }

    private long balanceOf(UUID accountId) {
        return accounts.findById(accountId).orElseThrow().getBalanceCents();
    }

    @Test
    void depositoCreditaContaEDebitaContaDoSistema() {
        Account account = newUserAccount();
        long systemBefore = balanceOf(LedgerService.SYSTEM_ACCOUNT_ID);

        ledgerService.deposit(account.getId(), 10_000, null, null, "deposito inicial");

        assertThat(balanceOf(account.getId())).isEqualTo(10_000);
        assertThat(balanceOf(LedgerService.SYSTEM_ACCOUNT_ID)).isEqualTo(systemBefore - 10_000);
    }

    @Test
    void transferenciaMoveSaldoEntreContas() {
        Account a = newUserAccount();
        Account b = newUserAccount();
        ledgerService.deposit(a.getId(), 10_000, null, null, "deposito");

        ledgerService.transfer(a.getId(), b.getId(), 3_000, null, null, "transferencia");

        assertThat(balanceOf(a.getId())).isEqualTo(7_000);
        assertThat(balanceOf(b.getId())).isEqualTo(3_000);
    }

    @Test
    void saldoInsuficienteNaoAlteraNenhumaConta() {
        Account a = newUserAccount();
        Account b = newUserAccount();
        ledgerService.deposit(a.getId(), 1_000, null, null, "deposito");

        assertThatThrownBy(() ->
                ledgerService.transfer(a.getId(), b.getId(), 2_000, null, null, "transferencia"))
                .isInstanceOf(InsufficientFundsException.class);

        assertThat(balanceOf(a.getId())).isEqualTo(1_000);
        assertThat(balanceOf(b.getId())).isZero();
    }

    @Test
    void transferenciaGeraDoisLancamentosQueSeEquilibram() {
        Account a = newUserAccount();
        Account b = newUserAccount();
        ledgerService.deposit(a.getId(), 5_000, null, null, "deposito");

        LedgerTransaction transaction =
                ledgerService.transfer(a.getId(), b.getId(), 1_200, null, null, "transferencia");

        List<LedgerEntry> list = entries.findByTransactionId(transaction.getId());
        long debits = list.stream()
                .filter(e -> e.getDirection() == EntryDirection.DEBIT)
                .mapToLong(LedgerEntry::getAmountCents).sum();
        long credits = list.stream()
                .filter(e -> e.getDirection() == EntryDirection.CREDIT)
                .mapToLong(LedgerEntry::getAmountCents).sum();

        assertThat(list).hasSize(2);
        assertThat(debits).isEqualTo(credits).isEqualTo(1_200);
    }
}
