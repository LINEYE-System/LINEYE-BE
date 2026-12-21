package com.lineye.lineye_be.ai.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

// A22 AI 분석 요청. alertId(대응 건 id)는 선택, limit은 생략하면 50
public record CreateAnalysisRequest(
        @NotBlank(message = "설비를 선택해 주세요.")
        String machineId,

        Long alertId,

        @NotBlank(message = "체결 위치를 선택해 주세요.")
        @Pattern(regexp = "^[LR]$", message = "체결 위치는 L 또는 R입니다.")
        String position,

        @Min(value = 1, message = "분석할 작업 수는 1~100입니다.")
        @Max(value = 100, message = "분석할 작업 수는 1~100입니다.")
        Integer limit,

        @NotBlank(message = "질문을 입력해 주세요.")
        @Size(max = 1000, message = "질문은 1000자 이하입니다.")
        String question
) {
}