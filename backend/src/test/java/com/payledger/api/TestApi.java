package com.payledger.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class TestApi {

    public static final String PASSWORD = "senha-forte-123";

    private static final Pattern TOKEN = Pattern.compile("\"accessToken\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern ACCOUNT_ID = Pattern.compile("\"accountId\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern BALANCE = Pattern.compile("\"balanceCents\"\\s*:\\s*(-?\\d+)");

    public record TestUser(String token, String accountId) {
    }

    private final int port;

    private final HttpClient client = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .build();

    public TestApi(int port) {
        this.port = port;
    }

    public static String find(Pattern pattern, String body) {
        Matcher matcher = pattern.matcher(body);
        assertThat(matcher.find()).as("padrao esperado na resposta: " + body).isTrue();
        return matcher.group(1);
    }

    public HttpResponse<String> send(String method, String path, String token, String json,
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

    public TestUser newUser() throws Exception {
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

    public long balance(TestUser user) throws Exception {
        return Long.parseLong(find(BALANCE,
                send("GET", "/api/accounts/me", user.token(), null, null).body()));
    }

    public HttpResponse<String> deposit(TestUser user, long cents) throws Exception {
        return send("POST", "/api/accounts/me/deposit", user.token(),
                "{\"amountCents\":" + cents + "}", null);
    }

    public HttpResponse<String> transfer(TestUser from, TestUser to, long cents) throws Exception {
        return send("POST", "/api/transfers", from.token(),
                "{\"toAccountId\":\"" + to.accountId() + "\",\"amountCents\":" + cents
                        + ",\"description\":\"teste\"}", UUID.randomUUID().toString());
    }

    public HttpResponse<String> statement(TestUser user, int page, int size) throws Exception {
        return send("GET", "/api/accounts/me/statement?page=" + page + "&size=" + size,
                user.token(), null, null);
    }
}
