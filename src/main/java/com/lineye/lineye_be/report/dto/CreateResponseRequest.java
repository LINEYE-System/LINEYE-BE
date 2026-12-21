package com.lineye.lineye_be.report.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

// A18 조치 기록 작성. alertId는 대응 건 id ("31"처럼 문자열로 와도 숫자로 읽는다)
public record CreateResponseRequest(
        @NotNull(message = "대응 건을 선택해 주세요.")
        Long alertId,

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