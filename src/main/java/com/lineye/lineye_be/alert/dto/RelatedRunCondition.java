package com.lineye.lineye_be.alert.dto;

import org.springframework.format.annotation.DateTimeFormat;

import java.time.OffsetDateTime;

// A11 조회 기간. 체결 종료 시각(ended_at) 기준 [from, to). 비우면 서비스가 대응 건 기간으로 채운다
public record RelatedRunCondition(
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime from,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime to) {
}