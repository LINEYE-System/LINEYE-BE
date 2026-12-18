package com.lineye.lineye_be.member.dto;

import jakarta.validation.constraints.NotBlank;

public record DeleteMeRequest(
        @NotBlank(message = "현재 비밀번호를 입력해 주세요.")
        String currentPassword
) {
}
