package com.lineye.lineye_be.product.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record DispositionRequest(
        @NotNull(message = "버전을 입력해 주세요.")
        Integer version,

        @NotNull(message = "처리 결정을 선택해 주세요.")
        DispositionDecision decision,

        @NotBlank(message = "판단 근거를 입력해 주세요.")
        @Size(max = 4000, message = "판단 근거는 4000자 이하로 입력해 주세요.")
        String reason
) {
}