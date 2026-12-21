package com.lineye.lineye_be.ai.dto;

import java.time.OffsetDateTime;

// 목록 한 줄 (A23, A08 analyses[]). 원인 후보·근거는 상세(A24)에서 본다
public record AnalysisListItem(String id, String machineId, String alertId, String position, String question,
                               AnalysisStatus status, String summary, String requesterId, String requesterName,
                               OffsetDateTime createdAt) {

    public static AnalysisListItem from(Analysis a) {
        return new AnalysisListItem(String.valueOf(a.getId()), a.getMachineId(),
                a.getIncidentId() == null ? null : String.valueOf(a.getIncidentId()),
                a.getPosition(), a.getQuestion(), a.getStatus(), a.getSummary(),
                String.valueOf(a.getRequesterId()), a.getRequesterName(), a.getCreatedAt());
    }
}