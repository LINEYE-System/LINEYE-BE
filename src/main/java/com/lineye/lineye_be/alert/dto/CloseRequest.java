package com.lineye.lineye_be.alert.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

// A10 대응 건 종료 요청
public record CloseRequest(
        @NotNull(message = "버전을 입력해 주세요.")
        Integer version,

        @NotBlank(message = "종료 사유를 입력해 주세요.")
        @Size(max = 4000, message = "종료 사유는 4000자 이하로 입력해 주세요.")
        String reason
) {
}