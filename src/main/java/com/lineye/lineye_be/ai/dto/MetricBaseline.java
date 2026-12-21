package com.lineye.lineye_be.ai.dto;

// 지표별 최신 관리한계 (조회 결과 그릇)
public record MetricBaseline(String metric, Double cl, Double ucl, Double lcl, Double mrUcl) {

    public AnalysisContext.Baseline toBaseline() {
        return new AnalysisContext.Baseline(cl, ucl, lcl, mrUcl);
    }
}