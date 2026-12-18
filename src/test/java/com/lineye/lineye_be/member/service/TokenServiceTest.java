package com.lineye.lineye_be.member.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import com.lineye.lineye_be.global.config.JwtConfig;
import com.lineye.lineye_be.global.config.JwtProperties;
import com.lineye.lineye_be.member.dto.Member;
import com.lineye.lineye_be.member.dto.Role;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

class TokenServiceTest {

    private final JwtProperties properties = new JwtProperties(
            "test-secret-key-for-jwt-at-least-32-bytes", Duration.ofMinutes(15), Duration.ofDays(7), false);
    private final JwtConfig jwtConfig = new JwtConfig(properties);
    private final JwtDecoder decoder = jwtConfig.jwtDecoder();
    private final TokenService tokenService = new TokenService(jwtConfig.jwtEncoder(), properties);

    @Test
    void 액세스_토큰에_회원_id와_역할이_들어간다() {
        Member member = new Member();
        member.setId(7L);
        member.setRole(Role.QUALITY);

        Jwt jwt = decoder.decode(tokenService.createAccessToken(member));

        assertThat(jwt.getSubject()).isEqualTo("7");
        assertThat(jwt.getClaimAsString("role")).isEqualTo("QUALITY");
        assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isEqualTo(Duration.ofMinutes(15));
    }

    @Test
    void 리프레시_토큰은_매번_다른_43자_문자열이다() {
        String first = tokenService.createRefreshToken();
        String second = tokenService.createRefreshToken();

        assertThat(first).hasSize(43).isNotEqualTo(second);
    }

    @Test
    void 해시는_같은_입력이면_같고_64자_16진수다() {
        String hash = tokenService.hash("abc");

        assertThat(hash)
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad")
                .isEqualTo(tokenService.hash("abc"))
                .hasSize(64);
    }
}