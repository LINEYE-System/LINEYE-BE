package com.lineye.lineye_be.product.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record HoldRequest(
        @NotNull(message = "버전을 입력해 주세요.")
        Integer version,

        @NotBlank(message = "보류 사유를 입력해 주세요.")
        @Size(max = 4000, message = "보류 사유는 4000자 이하로 입력해 주세요.")
        String reason
) {
}