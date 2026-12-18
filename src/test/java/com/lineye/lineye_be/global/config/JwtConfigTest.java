package com.lineye.lineye_be.global.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtValidationException;

class JwtConfigTest {

    private static final String SECRET = "test-secret-key-for-jwt-at-least-32-bytes";

    private final JwtConfig jwtConfig = config(SECRET);
    private final JwtEncoder encoder = jwtConfig.jwtEncoder();
    private final JwtDecoder decoder = jwtConfig.jwtDecoder();

    @Test
    void 발급한_토큰을_검증하면_내용이_그대로_나온다() {
        String token = issue(encoder, Instant.now(), Instant.now().plus(Duration.ofMinutes(15)));

        Jwt jwt = decoder.decode(token);

        assertThat(jwt.getSubject()).isEqualTo("1");
        assertThat(jwt.getClaimAsString("role")).isEqualTo("PRODUCTION");
        assertThat(jwt.getHeaders()).containsEntry("alg", "HS256");
    }

    @Test
    void 다른_키로_서명한_토큰은_거부한다() {
        JwtEncoder otherEncoder = config("another-secret-key-for-jwt-at-least-32-bytes").jwtEncoder();
        String token = issue(otherEncoder, Instant.now(), Instant.now().plus(Duration.ofMinutes(15)));

        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(BadJwtException.class);
    }

    @Test
    void 만료된_토큰은_거부한다() {
        Instant past = Instant.now().minus(Duration.ofHours(1));
        String token = issue(encoder, past, past.plus(Duration.ofMinutes(15)));

        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtValidationException.class);
    }

    @Test
    void 비밀키가_32바이트보다_짧으면_시작할_수_없다() {
        assertThatThrownBy(() -> config("short-secret"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32바이트");
    }

    private static JwtConfig config(String secret) {
        return new JwtConfig(new JwtProperties(secret, Duration.ofMinutes(15), Duration.ofDays(7), false));
    }

    private static String issue(JwtEncoder encoder, Instant issuedAt, Instant expiresAt) {
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject("1")
                .claim("role", "PRODUCTION")
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .build();
        return encoder.encode(JwtEncoderParameters.from(claims)).getTokenValue();
    }
}