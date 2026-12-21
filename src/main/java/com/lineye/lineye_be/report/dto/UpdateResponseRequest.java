package com.lineye.lineye_be.report.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

// A20 조치 기록 수정. 내용 전체를 새 값으로 바꾼다 (cause·analysisId를 빼고 보내면 빈 값이 된다)
public record UpdateResponseRequest(
        @NotNull(message = "버전을 입력해 주세요.")
        Integer version,

        @NotBlank(message = "제목을 입력해 주세요.")
        @Size(max = 200, message = "제목은 200자 이하입니다.")
        String title,

        @NotBlank(message = "점검 결과를 입력해 주세요.")
        @Size(max = 4000, message = "점검 결과는 4000자 이하입니다.")
        String inspectionNote,

        @Size(max = 4000, message = "원인은 4000자 이하입니다.")
        String cause,

        @NotBlank(message = "조치 내용을 입력해 주세요.")
        @Size(max = 4000, message = "조치 내용은 4000자 이하입니다.")
        String actionNote,

        Long analysisId
) {
}