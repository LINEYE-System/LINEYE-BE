package com.lineye.lineye_be.product.dto;

import org.springframework.format.annotation.DateTimeFormat;

import java.time.OffsetDateTime;

// A41 조회 기간. 체결 종료 시각 기준 [from, to). 비우면 대응 건 기간(A11과 같음)
public record RelatedProductCondition(
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime from,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime to) {
}