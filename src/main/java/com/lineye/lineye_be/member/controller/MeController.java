package com.lineye.lineye_be.member.controller;

import com.lineye.lineye_be.member.dto.MeResponse;
import com.lineye.lineye_be.member.service.MemberService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me")
@RequiredArgsConstructor
public class MeController {

    private final MemberService memberService;

    @GetMapping
    public MeResponse getMe(@AuthenticationPrincipal Jwt jwt) {
        return memberService.getMe(memberId(jwt));
    }

    // 액세스 토큰의 subject에 회원 id가 들어있다.
    private Long memberId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}