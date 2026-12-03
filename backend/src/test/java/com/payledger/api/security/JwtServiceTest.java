package com.payledger.api.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.payledger.api.user.User;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

class JwtServiceTest {

    private static final String ISSUER = "payledger-test";

    private final JwtConfig config = new JwtConfig();
    private final JwtProperties props =
            new JwtProperties("chave-de-teste-chave-de-teste-chave-de-teste", ISSUER, 5);
    private final SecretKey key = config.jwtKey(props);
    private final JwtService service = new JwtService(config.jwtEncoder(key), props);

    @Test
    void tokenEmitidoPodeSerLidoComAMesmaChave() {
        User user = new User("Ana", "ana@teste.com", "12345678901", "hash");

        String token = service.issueToken(user);
        Jwt jwt = config.jwtDecoder(key, props).decode(token);

        assertThat(jwt.getSubject()).isEqualTo(user.getId().toString());
        assertThat(jwt.getClaimAsString("email")).isEqualTo("ana@teste.com");
    }

    @Test
    void tokenAssinadoComOutraChaveEhRejeitado() {
        User user = new User("Ana", "ana@teste.com", "12345678901", "hash");
        String token = service.issueToken(user);

        JwtProperties other =
                new JwtProperties("outra-chave-outra-chave-outra-chave-outra", ISSUER, 5);
        JwtDecoder otherDecoder = config.jwtDecoder(config.jwtKey(other), other);

        assertThatThrownBy(() -> otherDecoder.decode(token)).isInstanceOf(JwtException.class);
    }
}
