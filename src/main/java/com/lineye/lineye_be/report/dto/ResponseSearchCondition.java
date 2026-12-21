package com.lineye.lineye_be.report.dto;

import org.springframework.format.annotation.DateTimeFormat;

import java.time.OffsetDateTime;

// A17 검색 조건. alertId는 대응 건 id, q는 제목에 포함된 글자, 기간 [from, to)는 작성 시각 기준
public record ResponseSearchCondition(
        Long alertId,
        String machineId,
        Long authorId,
        ResponseStatus status,
        String q,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime from,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime to) {
}