package com.lineye.lineye_be.member.controller;

import java.time.Duration;

import com.lineye.lineye_be.global.config.JwtProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

// 리프레시 토큰 쿠키를 만들고 지우는 곳 (로그인·재발급·로그아웃·비밀번호 변경·탈퇴에서 함께 쓴다)
@Component
@RequiredArgsConstructor
public class RefreshTokenCookie {

    public static final String NAME = "refresh_token";
    // 인증 API에만 쿠키가 붙도록 경로를 좁힌다
    private static final String PATH = "/api/v1/auth";

    private final JwtProperties jwtProperties;

    public ResponseCookie create(String refreshToken) {
        return build(refreshToken, jwtProperties.refreshTokenTtl());
    }

    // 같은 이름·경로에 Max-Age=0을 보내면 브라우저가 쿠키를 지운다
    public ResponseCookie expire() {
        return build("", Duration.ZERO);
    }

    private ResponseCookie build(String value, Duration maxAge) {
        return ResponseCookie.from(NAME, value)
                .httpOnly(true)
                .secure(jwtProperties.refreshCookieSecure())
                .sameSite("Strict")
                .path(PATH)
                .maxAge(maxAge)
                .build();
    }
}