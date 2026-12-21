package com.lineye.lineye_be.statistics.dto;

// 개별 경보 수 (유형별)
public record AlertCounts(long total, long nok, long spc, long notEvaluated) {
}