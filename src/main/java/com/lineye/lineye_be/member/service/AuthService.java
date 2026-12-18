package com.lineye.lineye_be.member.service;

import com.lineye.lineye_be.global.error.BusinessException;
import com.lineye.lineye_be.global.error.ErrorCode;
import com.lineye.lineye_be.member.dto.Member;
import com.lineye.lineye_be.member.dto.SignupRequest;
import com.lineye.lineye_be.member.dto.SignupResponse;
import com.lineye.lineye_be.member.mapper.MemberMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final MemberMapper memberMapper;
    private final PasswordEncoder passwordEncoder;

    @Transactional
    public SignupResponse signup(SignupRequest request) {
        Member member = new Member();
        member.setLoginId(request.loginId());
        member.setPasswordHash(passwordEncoder.encode(request.password()));
        member.setName(request.name());

        // 아이디 중복은 DB의 UNIQUE 제약으로 판단 (동시 가입도 한 명만 성공)
        try {
            memberMapper.insert(member);
        } catch (DuplicateKeyException e) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "이미 사용 중인 아이디입니다.");
        }

        // 역할(PRODUCTION) 등 DB 기본값이 채워진 상태로 응답
        Member saved = memberMapper.findByLoginId(request.loginId()).orElseThrow();
        return SignupResponse.from(saved);
    }
}
