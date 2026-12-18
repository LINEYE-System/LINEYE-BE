package com.lineye.lineye_be.member.mapper;

import com.lineye.lineye_be.member.dto.RefreshToken;
import org.apache.ibatis.annotations.Mapper;

import java.util.Optional;

@Mapper
public interface RefreshTokenMapper {

    void insert(RefreshToken refreshToken);

    Optional<RefreshToken> findByTokenHash(String tokenHash);

    // 지운 행 수를 돌려준다 (0이면 이미 쓰였거나 없는 토큰)
    int deleteByTokenHash(String tokenHash);

    int deleteByMemberId(Long memberId);
}