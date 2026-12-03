package com.payledger.api.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class AccountTest {

    @Test
    void creditoEDebitoAtualizamSaldo() {
        Account account = Account.forUser(UUID.randomUUID());
        account.credit(1000);
        account.debit(400);
        assertThat(account.getBalanceCents()).isEqualTo(600);
    }

    @Test
    void debitoMaiorQueSaldoLancaExcecaoEMantemSaldo() {
        Account account = Account.forUser(UUID.randomUUID());
        account.credit(500);
        assertThatThrownBy(() -> account.debit(501))
                .isInstanceOf(InsufficientFundsException.class);
        assertThat(account.getBalanceCents()).isEqualTo(500);
    }

    @Test
    void contaDeSistemaPodeFicarNegativa() {
        Account system = Account.system();
        system.debit(1000);
        assertThat(system.getBalanceCents()).isEqualTo(-1000);
    }
}
