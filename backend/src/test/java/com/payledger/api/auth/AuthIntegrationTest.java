package com.payledger.api.auth;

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
class AuthIntegrationTest {

    private static final String PASSWORD = "senha-forte-123";
    private static final Pattern TOKEN = Pattern.compile("\"accessToken\"\\s*:\\s*\"([^\"]+)\"");

    @Value("${local.server.port}")
    private int port;

    private final HttpClient client = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .build();

    private HttpResponse<String> post(String path, String json) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> get(String path, String token) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET();
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private String uniqueEmail() {
        return UUID.randomUUID() + "@teste.com";
    }

    private String uniqueCpf() {
        return String.valueOf(ThreadLocalRandom.current().nextLong(10_000_000_000L, 100_000_000_000L));
    }

    private String registerJson(String email, String cpf, String password) {
        return "{\"name\":\"Ana Teste\",\"email\":\"" + email + "\",\"cpf\":\"" + cpf
                + "\",\"password\":\"" + password + "\"}";
    }

    private String loginJson(String email, String password) {
        return "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
    }

    private String extractToken(String body) {
        Matcher matcher = TOKEN.matcher(body);
        assertThat(matcher.find()).as("resposta deve conter accessToken").isTrue();
        return matcher.group(1);
    }

    @Test
    void cadastroCriaUsuarioEConta() throws Exception {
        HttpResponse<String> response = post("/api/auth/register",
                registerJson(uniqueEmail(), uniqueCpf(), PASSWORD));

        assertThat(response.statusCode()).isEqualTo(201);
        assertThat(response.body()).contains("accountId");
    }

    @Test
    void emailDuplicadoRetorna409() throws Exception {
        String email = uniqueEmail();
        post("/api/auth/register", registerJson(email, uniqueCpf(), PASSWORD));

        HttpResponse<String> second = post("/api/auth/register",
                registerJson(email, uniqueCpf(), PASSWORD));

        assertThat(second.statusCode()).isEqualTo(409);
    }

    @Test
    void dadosInvalidosRetornam400() throws Exception {
        HttpResponse<String> response = post("/api/auth/register",
                registerJson(uniqueEmail(), uniqueCpf(), "123"));

        assertThat(response.statusCode()).isEqualTo(400);
    }

    @Test
    void loginComSenhaCorretaRetornaToken() throws Exception {
        String email = uniqueEmail();
        post("/api/auth/register", registerJson(email, uniqueCpf(), PASSWORD));

        HttpResponse<String> response = post("/api/auth/login", loginJson(email, PASSWORD));

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(extractToken(response.body())).isNotBlank();
    }

    @Test
    void loginComSenhaErradaRetorna401() throws Exception {
        String email = uniqueEmail();
        post("/api/auth/register", registerJson(email, uniqueCpf(), PASSWORD));

        HttpResponse<String> response = post("/api/auth/login", loginJson(email, "senha-errada-999"));

        assertThat(response.statusCode()).isEqualTo(401);
    }

    @Test
    void rotaProtegidaExigeToken() throws Exception {
        String email = uniqueEmail();
        post("/api/auth/register", registerJson(email, uniqueCpf(), PASSWORD));
        String token = extractToken(post("/api/auth/login", loginJson(email, PASSWORD)).body());

        assertThat(get("/api/me", null).statusCode()).isEqualTo(401);

        HttpResponse<String> withToken = get("/api/me", token);
        assertThat(withToken.statusCode()).isEqualTo(200);
        assertThat(withToken.body()).contains(email);
    }
}
