package com.lineye.lineye_be.statistics.dto;

import java.time.OffsetDateTime;

// A25 응답. from·to는 실제로 집계한 범위(기본값을 채운 값)
public record StatisticsResponse(OffsetDateTime from, OffsetDateTime to, String machineId,
                                 RunCounts runCounts, ProductCounts productCounts,
                                 SpcCounts spcCounts, AlertCounts alerts) {
}