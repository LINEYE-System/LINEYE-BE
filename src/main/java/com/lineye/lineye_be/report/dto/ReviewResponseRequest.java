package com.lineye.lineye_be.report.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

// 반려(REJECT)일 때 comment 필수 검사는 Service에서 한다 (승인은 의견 없이도 가능)
public record ReviewResponseRequest(
        @NotNull(message = "버전을 입력해 주세요.")
        Integer version,

        @NotNull(message = "검토 결과를 선택해 주세요.")
        ReviewDecision decision,

        @Size(max = 4000, message = "검토 의견은 4000자 이하로 입력해 주세요.")
        String comment
) {
}