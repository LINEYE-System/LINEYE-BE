package com.lineye.lineye_be.ai.dto;

// 지표별 I·MR 이상 건수 (조회 결과 그릇)
public record MetricSignal(String metric, int iAbnormal, int mrAbnormal) {
}