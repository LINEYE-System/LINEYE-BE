package com.lineye.lineye_be.member.service;

import com.lineye.lineye_be.global.error.BusinessException;
import com.lineye.lineye_be.global.error.ErrorCode;
import com.lineye.lineye_be.member.dto.MeResponse;
import com.lineye.lineye_be.member.dto.Member;
import com.lineye.lineye_be.member.mapper.MemberMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MemberService {

    private final MemberMapper memberMapper;

    @Transactional(readOnly = true)
    public MeResponse getMe(Long memberId) {
        return MeResponse.from(findActiveMember(memberId));
    }

    // 토큰은 아직 유효해도(최대 15분) 탈퇴·삭제된 회원이면 401로 막는다
    private Member findActiveMember(Long memberId) {
        return memberMapper.findById(memberId)
                .filter(Member::isActive)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED));
    }
}