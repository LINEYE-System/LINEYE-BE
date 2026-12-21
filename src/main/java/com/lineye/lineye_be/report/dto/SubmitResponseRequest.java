package com.lineye.lineye_be.report.dto;

import jakarta.validation.constraints.NotNull;

public record SubmitResponseRequest(
        @NotNull(message = "버전을 입력해 주세요.")
        Integer version
) {
}
