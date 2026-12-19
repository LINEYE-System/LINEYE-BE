package com.lineye.lineye_be.alert.dto;

import org.springframework.format.annotation.DateTimeFormat;

import java.time.OffsetDateTime;

// A07 검색 조건. 기간 [from, to)는 최근 경보 시각(last_at) 기준
public record IncidentSearchCondition(
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime from,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime to,
        String machineId,
        AlertType type,
        IncidentStatus status,
        Long assigneeId) {
}
