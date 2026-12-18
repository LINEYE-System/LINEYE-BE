package com.lineye.lineye_be.member.controller;

import com.lineye.lineye_be.member.dto.DeleteMeRequest;
import com.lineye.lineye_be.member.dto.MeResponse;
import com.lineye.lineye_be.member.dto.UpdateMeRequest;
import com.lineye.lineye_be.member.service.MemberService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/me")
@RequiredArgsConstructor
public class MeController {

    private final MemberService memberService;
    private final RefreshTokenCookie refreshTokenCookie;

    @GetMapping
    public MeResponse getMe(@AuthenticationPrincipal Jwt jwt) {
        return memberService.getMe(memberId(jwt));
    }

    @PatchMapping
    public ResponseEntity<MeResponse> updateMe(@AuthenticationPrincipal Jwt jwt,
                                               @Valid @RequestBody UpdateMeRequest request) {
        MeResponse me = memberService.updateMe(memberId(jwt), request);
        ResponseEntity.BodyBuilder response = ResponseEntity.ok();
        if (request.changesPassword()) {
            // 서버의 리프레시 토큰은 모두 지웠으니 브라우저 쿠키도 지운다
            response.header(HttpHeaders.SET_COOKIE, refreshTokenCookie.expire().toString());
        }
        return response.body(me);
    }

    @DeleteMapping
    public ResponseEntity<Void> deleteMe(@AuthenticationPrincipal Jwt jwt,
                                         @Valid @RequestBody DeleteMeRequest request) {
        memberService.deleteMe(memberId(jwt), request);
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, refreshTokenCookie.expire().toString())
                .build();
    }

    // 액세스 토큰의 subject에 회원 id가 들어있다.
    private Long memberId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}