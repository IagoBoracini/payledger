package com.payledger.api.account;

import static org.assertj.core.api.Assertions.assertThat;

import com.payledger.api.TestcontainersConfiguration;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class AccountApiIntegrationTest {

    private static final String PASSWORD = "senha-forte-123";
    private static final Pattern TOKEN = Pattern.compile("\"accessToken\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern ACCOUNT_ID = Pattern.compile("\"accountId\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern BALANCE = Pattern.compile("\"balanceCents\"\\s*:\\s*(-?\\d+)");

    record TestUser(String token, String accountId) {
    }

    @Value("${local.server.port}")
    private int port;

    private final HttpClient client = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .build();

    private HttpResponse<String> send(String method, String path, String token, String json) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .header("Idempotency-Key", UUID.randomUUID().toString());
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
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
                        + "\",\"password\":\"" + PASSWORD + "\"}");
        String accountId = find(ACCOUNT_ID, register.body());
        HttpResponse<String> login = send("POST", "/api/auth/login", null,
                "{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}");
        return new TestUser(find(TOKEN, login.body()), accountId);
    }

    private long balance(TestUser user) throws Exception {
        return Long.parseLong(find(BALANCE, send("GET", "/api/accounts/me", user.token(), null).body()));
    }

    private HttpResponse<String> deposit(TestUser user, long cents) throws Exception {
        return send("POST", "/api/accounts/me/deposit", user.token(), "{\"amountCents\":" + cents + "}");
    }

    private HttpResponse<String> transfer(TestUser from, TestUser to, long cents) throws Exception {
        return send("POST", "/api/transfers", from.token(),
                "{\"toAccountId\":\"" + to.accountId() + "\",\"amountCents\":" + cents
                        + ",\"description\":\"teste\"}");
    }

    @Test
    void contaNovaComecaZerada() throws Exception {
        TestUser user = newUser();

        assertThat(balance(user)).isZero();
    }

    @Test
    void depositoAumentaSaldo() throws Exception {
        TestUser user = newUser();

        HttpResponse<String> response = deposit(user, 10_000);

        assertThat(response.statusCode()).isEqualTo(201);
        assertThat(balance(user)).isEqualTo(10_000);
    }

    @Test
    void transferenciaMoveSaldoEntreContas() throws Exception {
        TestUser a = newUser();
        TestUser b = newUser();
        deposit(a, 10_000);

        HttpResponse<String> response = transfer(a, b, 3_000);

        assertThat(response.statusCode()).isEqualTo(201);
        assertThat(balance(a)).isEqualTo(7_000);
        assertThat(balance(b)).isEqualTo(3_000);
    }

    @Test
    void saldoInsuficienteRetorna422() throws Exception {
        TestUser a = newUser();
        TestUser b = newUser();

        HttpResponse<String> response = transfer(a, b, 500);

        assertThat(response.statusCode()).isEqualTo(422);
        assertThat(balance(b)).isZero();
    }

    @Test
    void transferirParaAPropriaContaRetorna400() throws Exception {
        TestUser a = newUser();
        deposit(a, 1_000);

        HttpResponse<String> response = transfer(a, a, 100);

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(balance(a)).isEqualTo(1_000);
    }

    @Test
    void valorInvalidoRetorna400() throws Exception {
        TestUser user = newUser();

        HttpResponse<String> response = deposit(user, -5);

        assertThat(response.statusCode()).isEqualTo(400);
    }

    @Test
    void semTokenRetorna401() throws Exception {
        assertThat(send("GET", "/api/accounts/me", null, null).statusCode()).isEqualTo(401);
        assertThat(send("POST", "/api/transfers", null,
                "{\"toAccountId\":\"" + UUID.randomUUID() + "\",\"amountCents\":100}").statusCode())
                .isEqualTo(401);
    }
}
