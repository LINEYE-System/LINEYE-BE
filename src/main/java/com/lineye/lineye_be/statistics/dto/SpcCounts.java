package com.lineye.lineye_be.statistics.dto;

// 작업별 SPC 판정 수. 미평가는 이상률 분모에서 뺀다: abnormalRate = abnormal / (normal + abnormal)
public record SpcCounts(long total, long normal, long abnormal, long notEvaluated, Double abnormalRate) {
}