package com.payledger.api.ledger;

import static org.assertj.core.api.Assertions.assertThat;

import com.payledger.api.TestcontainersConfiguration;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class IdempotencyIntegrationTest {

    private static final String PASSWORD = "senha-forte-123";
    private static final Pattern TOKEN = Pattern.compile("\"accessToken\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern ACCOUNT_ID = Pattern.compile("\"accountId\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern BALANCE = Pattern.compile("\"balanceCents\"\\s*:\\s*(-?\\d+)");
    private static final Pattern TRANSACTION_ID = Pattern.compile("\"transactionId\"\\s*:\\s*\"([^\"]+)\"");

    record TestUser(String token, String accountId) {
    }

    @Value("${local.server.port}")
    private int port;

    private final HttpClient client = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .build();

    private HttpResponse<String> send(String method, String path, String token, String json,
                                      String idempotencyKey) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json");
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        if (idempotencyKey != null) {
            builder.header("Idempotency-Key", idempotencyKey);
        }
        HttpRequest.BodyPublisher body = json == null
                ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(json);
        return client.send(builder.method(method, body).build(), HttpResponse.BodyHandlers.ofString());
    }

    private String find(Pattern pattern, String body) {
        Matcher matcher = pattern.matcher(body);
        assertThat(matcher.find()).as("padrao esperado na resposta: " + body).isTrue();
        return matcher.group(1);
    }

    private TestUser newUser() throws Exception {
        String email = UUID.randomUUID() + "@teste.com";
        String cpf = String.valueOf(ThreadLocalRandom.current().nextLong(10_000_000_000L, 100_000_000_000L));
        HttpResponse<String> register = send("POST", "/api/auth/register", null,
                "{\"name\":\"Ana Teste\",\"email\":\"" + email + "\",\"cpf\":\"" + cpf
                        + "\",\"password\":\"" + PASSWORD + "\"}", null);
        String accountId = find(ACCOUNT_ID, register.body());
        HttpResponse<String> login = send("POST", "/api/auth/login", null,
                "{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}", null);
        return new TestUser(find(TOKEN, login.body()), accountId);
    }

    private long balance(TestUser user) throws Exception {
        return Long.parseLong(find(BALANCE,
                send("GET", "/api/accounts/me", user.token(), null, null).body()));
    }

    private void deposit(TestUser user, long cents) throws Exception {
        send("POST", "/api/accounts/me/deposit", user.token(), "{\"amountCents\":" + cents + "}", null);
    }

    private HttpResponse<String> transfer(TestUser from, TestUser to, long cents, String key) throws Exception {
        return send("POST", "/api/transfers", from.token(),
                "{\"toAccountId\":\"" + to.accountId() + "\",\"amountCents\":" + cents
                        + ",\"description\":\"teste\"}", key);
    }

    @Test
    void mesmaChaveNaoTransfereDuasVezes() throws Exception {
        TestUser a = newUser();
        TestUser b = newUser();
        deposit(a, 10_000);
        String key = UUID.randomUUID().toString();

        HttpResponse<String> first = transfer(a, b, 3_000, key);
        HttpResponse<String> second = transfer(a, b, 3_000, key);

        assertThat(first.statusCode()).isEqualTo(201);
        assertThat(second.statusCode()).isEqualTo(200);
        assertThat(find(TRANSACTION_ID, second.body())).isEqualTo(find(TRANSACTION_ID, first.body()));
        assertThat(balance(a)).isEqualTo(7_000);
        assertThat(balance(b)).isEqualTo(3_000);
    }

    @Test
    void mesmaChaveComValorDiferenteRetorna422() throws Exception {
        TestUser a = newUser();
        TestUser b = newUser();
        deposit(a, 10_000);
        String key = UUID.randomUUID().toString();

        transfer(a, b, 3_000, key);
        HttpResponse<String> second = transfer(a, b, 4_000, key);

        assertThat(second.statusCode()).isEqualTo(422);
        assertThat(balance(a)).isEqualTo(7_000);
        assertThat(balance(b)).isEqualTo(3_000);
    }

    @Test
    void semChaveRetorna400() throws Exception {
        TestUser a = newUser();
        TestUser b = newUser();
        deposit(a, 1_000);

        HttpResponse<String> response = transfer(a, b, 100, null);

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(balance(a)).isEqualTo(1_000);
    }

    @Test
    void mesmaChaveEmPedidosSimultaneosTransfereUmaVez() throws Exception {
        TestUser a = newUser();
        TestUser b = newUser();
        deposit(a, 10_000);
        String key = UUID.randomUUID().toString();

        ExecutorService pool = Executors.newFixedThreadPool(6);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<HttpResponse<String>>> futures = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            futures.add(pool.submit(() -> {
                start.await();
                return transfer(a, b, 3_000, key);
            }));
        }
        start.countDown();

        long created = 0;
        for (Future<HttpResponse<String>> future : futures) {
            int status = future.get(60, TimeUnit.SECONDS).statusCode();
            assertThat(status).isIn(200, 201, 409);
            if (status == 201) {
                created++;
            }
        }
        pool.shutdown();

        assertThat(created).isEqualTo(1);
        assertThat(balance(a)).isEqualTo(7_000);
        assertThat(balance(b)).isEqualTo(3_000);
    }
}
