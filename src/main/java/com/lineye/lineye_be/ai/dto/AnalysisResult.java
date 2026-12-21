package com.lineye.lineye_be.ai.dto;

import java.util.List;

// AI 답 (ai_analysis.response의 모양). evidence는 AI가 아니라 서버가 계산한 숫자
public record AnalysisResult(String summary,
                             List<String> candidates,
                             List<String> checks,
                             List<Evidence> evidence,
                             List<String> limitations) {

    // 실패·요청 중이라 답이 없을 때
    public static final AnalysisResult EMPTY = new AnalysisResult(null, List.of(), List.of(), List.of(), List.of());

    public record Evidence(String metric, Double baselineMean, Double recentMean, String note) {
    }
}