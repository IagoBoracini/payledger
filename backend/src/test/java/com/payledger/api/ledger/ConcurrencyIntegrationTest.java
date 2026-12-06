package com.payledger.api.ledger;

import static org.assertj.core.api.Assertions.assertThat;

import com.payledger.api.TestcontainersConfiguration;
import com.payledger.api.account.Account;
import com.payledger.api.account.AccountRepository;
import com.payledger.api.user.User;
import com.payledger.api.user.UserRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class ConcurrencyIntegrationTest {

    @Autowired
    private LedgerService ledgerService;

    @Autowired
    private AccountRepository accounts;

    @Autowired
    private UserRepository users;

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
    void transferenciasSimultaneasMantemSaldoConsistente() throws Exception {
        Account a = newUserAccount();
        Account b = newUserAccount();
        ledgerService.deposit(a.getId(), 10_000, null, null, "deposito");

        int attempts = 40;
        ExecutorService pool = Executors.newFixedThreadPool(16);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Boolean>> results = new ArrayList<>();
        for (int i = 0; i < attempts; i++) {
            results.add(pool.submit(() -> {
                start.await();
                try {
                    ledgerService.transfer(a.getId(), b.getId(), 1_000, null, null, "concorrente");
                    return true;
                } catch (Exception e) {
                    return false;
                }
            }));
        }
        start.countDown();

        long successes = 0;
        for (Future<Boolean> result : results) {
            if (result.get(60, TimeUnit.SECONDS)) {
                successes++;
            }
        }
        pool.shutdown();

        long balanceA = balanceOf(a.getId());
        long balanceB = balanceOf(b.getId());
        assertThat(successes).isBetween(1L, 10L);
        assertThat(balanceA).isEqualTo(10_000 - successes * 1_000);
        assertThat(balanceB).isEqualTo(successes * 1_000);
        assertThat(balanceA + balanceB).isEqualTo(10_000);
        assertThat(balanceA).isGreaterThanOrEqualTo(0);
    }
}
