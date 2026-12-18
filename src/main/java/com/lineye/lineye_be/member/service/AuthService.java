package com.lineye.lineye_be.member.service;

import java.time.OffsetDateTime;

import com.lineye.lineye_be.global.config.JwtProperties;
import com.lineye.lineye_be.global.error.BusinessException;
import com.lineye.lineye_be.global.error.ErrorCode;
import com.lineye.lineye_be.member.dto.IssuedTokens;
import com.lineye.lineye_be.member.dto.LoginRequest;
import com.lineye.lineye_be.member.dto.Member;
import com.lineye.lineye_be.member.dto.RefreshToken;
import com.lineye.lineye_be.member.dto.SignupRequest;
import com.lineye.lineye_be.member.dto.SignupResponse;
import com.lineye.lineye_be.member.mapper.MemberMapper;
import com.lineye.lineye_be.member.mapper.RefreshTokenMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final MemberMapper memberMapper;
    private final RefreshTokenMapper refreshTokenMapper;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final JwtProperties jwtProperties;

    @Transactional
    public SignupResponse signup(SignupRequest request) {
        Member member = new Member();
        member.setLoginId(request.loginId());
        member.setPasswordHash(passwordEncoder.encode(request.password()));
        member.setName(request.name());

        // 아이디 중복은 DB의 UNIQUE 제약으로 판단한다 (동시 가입도 한 명만 성공)
        try {
            memberMapper.insert(member);
        } catch (DuplicateKeyException e) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "이미 사용 중인 아이디입니다.");
        }

        // 역할(PRODUCTION) 등 DB 기본값이 채워진 상태로 응답한다
        Member saved = memberMapper.findByLoginId(request.loginId()).orElseThrow();
        return SignupResponse.from(saved);
    }

    @Transactional
    public IssuedTokens login(LoginRequest request) {
        // 없는 아이디, 비활성 계정, 비밀번호 불일치를 구분하지 않고 같은 401로 응답한다
        Member member = memberMapper.findByLoginId(request.loginId())
                .filter(Member::isActive)
                .filter(m -> passwordEncoder.matches(request.password(), m.getPasswordHash()))
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED, "아이디 또는 비밀번호가 올바르지 않습니다."));

        return issueTokens(member);
    }

    @Transactional
    public IssuedTokens refresh(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new BusinessException(ErrorCode.UNAUTHENTICATED);
        }
        String tokenHash = tokenService.hash(refreshToken);

        // 없는 토큰(로그아웃·이미 교체됨)이거나 만료된 토큰이면 401
        RefreshToken saved = refreshTokenMapper.findByTokenHash(tokenHash)
                .filter(token -> token.getExpiresAt().isAfter(OffsetDateTime.now()))
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED));

        // 쓴 토큰은 바로 지운다. 동시에 같은 토큰이 오면 한 요청만 1을 받는다
        if (refreshTokenMapper.deleteByTokenHash(tokenHash) != 1) {
            throw new BusinessException(ErrorCode.UNAUTHENTICATED);
        }

        // 역할은 토큰이 아니라 DB의 최신 값으로 다시 넣는다. 비활성 회원이면 401
        Member member = memberMapper.findById(saved.getMemberId())
                .filter(Member::isActive)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED));

        return issueTokens(member);
    }

    @Transactional
    public void logout(String refreshToken) {
        // 쿠키가 없거나 이미 지워진 토큰이어도 그대로 성공(204) 처리한다
        if (refreshToken != null && !refreshToken.isBlank()) {
            refreshTokenMapper.deleteByTokenHash(tokenService.hash(refreshToken));
        }
    }

    // 새 리프레시 토큰을 DB에 해시로 저장하고, 액세스 토큰과 함께 돌려준다
    private IssuedTokens issueTokens(Member member) {
        String refreshToken = tokenService.createRefreshToken();

        RefreshToken saved = new RefreshToken();
        saved.setMemberId(member.getId());
        saved.setTokenHash(tokenService.hash(refreshToken));
        saved.setExpiresAt(OffsetDateTime.now().plus(jwtProperties.refreshTokenTtl()));
        refreshTokenMapper.insert(saved);

        return new IssuedTokens(tokenService.createAccessToken(member), refreshToken, member);
    }
}