package com.lineye.lineye_be.member.service;

import com.lineye.lineye_be.global.error.BusinessException;
import com.lineye.lineye_be.global.error.ErrorCode;
import com.lineye.lineye_be.member.dto.DeleteMeRequest;
import com.lineye.lineye_be.member.dto.MeResponse;
import com.lineye.lineye_be.member.dto.Member;
import com.lineye.lineye_be.member.dto.UpdateMeRequest;
import com.lineye.lineye_be.member.mapper.MemberMapper;
import com.lineye.lineye_be.member.mapper.RefreshTokenMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MemberService {

    private final MemberMapper memberMapper;
    private final RefreshTokenMapper refreshTokenMapper;
    private final PasswordEncoder passwordEncoder;

    @Transactional(readOnly = true)
    public MeResponse getMe(Long memberId) {
        return MeResponse.from(findActiveMember(memberId));
    }

    @Transactional
    public MeResponse updateMe(Long memberId, UpdateMeRequest request) {
        Member member = findActiveMember(memberId);
        if (request.name() == null && request.newPassword() == null) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "바꿀 내용이 없습니다.");
        }
        verifyPassword(member, request.currentPassword());

        if (request.name() != null) {
            memberMapper.updateName(memberId, request.name());
        }
        if (request.changesPassword()) {
            memberMapper.updatePassword(memberId, passwordEncoder.encode(request.newPassword()));
            // 비밀번호가 바뀌면 지금 기기를 포함해 모든 기기에서 다시 로그인하게 한다
            refreshTokenMapper.deleteByMemberId(memberId);
        }
        return MeResponse.from(findActiveMember(memberId));
    }

    @Transactional
    public void deleteMe(Long memberId, DeleteMeRequest request) {
        Member member = findActiveMember(memberId);
        verifyPassword(member, request.currentPassword());

        // 행은 지우지 않고 비활성화만 한다 (과거 조치 기록의 작성자 정보 보존)
        memberMapper.deactivate(memberId);
        refreshTokenMapper.deleteByMemberId(memberId);
    }

    // 토큰은 아직 유효해도(최대 15분) 탈퇴·삭제된 회원이면 401로 막는다
    private Member findActiveMember(Long memberId) {
        return memberMapper.findById(memberId)
                .filter(Member::isActive)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED));
    }

    // 현재 비밀번호가 틀리면 400 + fieldErrors(currentPassword)
    private void verifyPassword(Member member, String rawPassword) {
        if (!passwordEncoder.matches(rawPassword, member.getPasswordHash())) {
            throw BusinessException.invalidField("currentPassword", "현재 비밀번호가 올바르지 않습니다.");
        }
    }
}