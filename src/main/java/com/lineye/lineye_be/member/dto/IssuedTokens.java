package com.lineye.lineye_be.member.dto;

// 서비스가 컨트롤러에 넘기는 발급 결과 (리프레시 토큰은 쿠키로, 나머지는 본문으로 나간다)
public record IssuedTokens(String accessToken, String refreshToken, Member member) {
}