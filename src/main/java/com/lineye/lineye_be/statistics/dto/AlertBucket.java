package com.lineye.lineye_be.statistics.dto;

import java.time.LocalDateTime;

// 구간 하나의 경보 수 (조회 결과 그릇)
public record AlertBucket(LocalDateTime start, long alertTotal) {
}