package com.lineye.lineye_be.statistics.dto;

import java.time.OffsetDateTime;

// 추이 차트의 점 하나. 작업이 없는 구간도 0으로 채우고 nokRate는 null
public record SeriesPoint(OffsetDateTime start, long runTotal, long runNok, Double nokRate,
                          long spcAbnormal, long alertTotal) {
}