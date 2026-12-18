package com.lineye.lineye_be.member.dto;

import java.time.OffsetDateTime;

public record MeResponse(String id, String loginId, String name, Role role, OffsetDateTime createdAt) {

    public static MeResponse from(Member member) {
        return new MeResponse(String.valueOf(member.getId()), member.getLoginId(), member.getName(),
                member.getRole(), member.getCreatedAt());
    }
}