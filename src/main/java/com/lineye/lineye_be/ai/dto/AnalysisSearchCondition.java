package com.lineye.lineye_be.ai.dto;

// A23 검색 조건. alertId는 대응 건 id
public record AnalysisSearchCondition(String machineId, Long alertId) {
}