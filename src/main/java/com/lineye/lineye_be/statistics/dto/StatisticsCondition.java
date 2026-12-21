package com.lineye.lineye_be.statistics.dto;

import org.springframework.format.annotation.DateTimeFormat;

import java.time.OffsetDateTime;

// A25 화면에서 받은 조건. 비어 있는 값은 Service가 기본값으로 채운다
public record StatisticsCondition(
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime from,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime to,
        String machineId,
        StatisticsBucket bucket) {
}