package com.lineye.lineye_be.statistics.dto;

import java.time.OffsetDateTime;

// 기본값까지 채운 집계 범위 [from, to). machineId가 null이면 전체 설비
public record StatisticsQuery(String machineId, OffsetDateTime from, OffsetDateTime to, StatisticsBucket bucket) {
}