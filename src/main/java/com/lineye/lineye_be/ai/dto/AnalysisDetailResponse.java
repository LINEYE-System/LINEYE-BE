package com.lineye.lineye_be.ai.dto;

import tools.jackson.databind.JsonNode;

import java.time.OffsetDateTime;
import java.util.List;

// A24 상세 (A22 응답도 같은 모양). AI 답을 평평하게 펼치고, AI에게 보낸 근거(context)를 함께 준다
public record AnalysisDetailResponse(String id, String machineId, String alertId, String position, int limit,
                                     String question, AnalysisStatus status,
                                     String summary, List<String> candidates, List<String> checks,
                                     List<AnalysisResult.Evidence> evidence, List<String> limitations,
                                     String errorCode, String requesterId, String requesterName,
                                     OffsetDateTime createdAt, OffsetDateTime completedAt,
                                     JsonNode context) {

    public static AnalysisDetailResponse of(Analysis a, AnalysisResult r, JsonNode context) {
        return new AnalysisDetailResponse(String.valueOf(a.getId()), a.getMachineId(),
                a.getIncidentId() == null ? null : String.valueOf(a.getIncidentId()),
                a.getPosition(), a.getSampleLimit(), a.getQuestion(), a.getStatus(),
                r.summary(), r.candidates(), r.checks(), r.evidence(), r.limitations(),
                a.getErrorCode(), String.valueOf(a.getRequesterId()), a.getRequesterName(),
                a.getCreatedAt(), a.getCompletedAt(), context);
    }
}