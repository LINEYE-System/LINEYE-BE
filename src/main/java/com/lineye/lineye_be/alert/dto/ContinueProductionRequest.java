package com.lineye.lineye_be.alert.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

// A40 생산 지속 판단 요청
public record ContinueProductionRequest(
        @NotNull(message = "버전을 입력해 주세요.")
        Integer version,

        @NotBlank(message = "생산 지속 근거를 입력해 주세요.")
        @Size(max = 4000, message = "생산 지속 근거는 4000자 이하로 입력해 주세요.")
        String reason
) {
}