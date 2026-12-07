package com.payledger.api.ledger;

import static org.assertj.core.api.Assertions.assertThat;

import com.payledger.api.TestApi;
import com.payledger.api.TestApi.TestUser;
import com.payledger.api.TestcontainersConfiguration;
import java.net.http.HttpResponse;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class StatementApiIntegrationTest {

    private static final Pattern TYPE = Pattern.compile("\"type\"\\s*:\\s*\"([A-Z]+)\"");
    private static final Pattern DIRECTION = Pattern.compile("\"direction\"\\s*:\\s*\"([A-Z]+)\"");
    private static final Pattern COUNTERPART = Pattern.compile("\"counterpartAccountId\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern TOTAL = Pattern.compile("\"totalElements\"\\s*:\\s*(\\d+)");

    @Value("${local.server.port}")
    private int port;

    private TestApi api;

    @BeforeEach
    void setUp() {
        api = new TestApi(port);
    }

    private int countItems(String body) {
        return body.split("\"entryId\"", -1).length - 1;
    }

    @Test
    void extratoListaDoMaisRecenteParaOMaisAntigo() throws Exception {
        TestUser a = api.newUser();
        TestUser b = api.newUser();
        api.deposit(a, 10_000);
        api.transfer(a, b, 3_000);

        HttpResponse<String> response = api.statement(a, 0, 20);
        String body = response.body();

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(countItems(body)).isEqualTo(2);
        assertThat(TestApi.find(TOTAL, body)).isEqualTo("2");
        assertThat(TestApi.find(TYPE, body)).isEqualTo("TRANSFER");
        assertThat(TestApi.find(DIRECTION, body)).isEqualTo("DEBIT");
        assertThat(body).contains("DEPOSIT");
    }

    @Test
    void destinatarioVeCreditoComAContaDeOrigem() throws Exception {
        TestUser a = api.newUser();
        TestUser b = api.newUser();
        api.deposit(a, 10_000);
        api.transfer(a, b, 3_000);

        String body = api.statement(b, 0, 20).body();

        assertThat(TestApi.find(DIRECTION, body)).isEqualTo("CREDIT");
        assertThat(TestApi.find(COUNTERPART, body)).isEqualTo(a.accountId());
    }

    @Test
    void depositoNaoExpoeContaDoSistema() throws Exception {
        TestUser a = api.newUser();
        api.deposit(a, 5_000);

        String body = api.statement(a, 0, 20).body();

        assertThat(countItems(body)).isEqualTo(1);
        assertThat(COUNTERPART.matcher(body).find()).isFalse();
    }

    @Test
    void paginacaoDivideOsResultados() throws Exception {
        TestUser a = api.newUser();
        api.deposit(a, 1_000);
        api.deposit(a, 2_000);
        api.deposit(a, 3_000);

        String firstPage = api.statement(a, 0, 2).body();
        String secondPage = api.statement(a, 1, 2).body();

        assertThat(countItems(firstPage)).isEqualTo(2);
        assertThat(TestApi.find(TOTAL, firstPage)).isEqualTo("3");
        assertThat(countItems(secondPage)).isEqualTo(1);
    }

    @Test
    void semTokenRetorna401() throws Exception {
        HttpResponse<String> response =
                api.send("GET", "/api/accounts/me/statement", null, null, null);

        assertThat(response.statusCode()).isEqualTo(401);
    }
}
