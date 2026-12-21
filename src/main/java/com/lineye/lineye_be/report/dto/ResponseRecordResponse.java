package com.lineye.lineye_be.report.dto;

import java.time.OffsetDateTime;

// 조치 기록 응답 (A18·A19·A20·A35). id는 모두 숫자 문자열, alertId는 대응 건 id
public record ResponseRecordResponse(String id, String alertId, String machineId,
                                     String title, String inspectionNote, String cause, String actionNote,
                                     String analysisId, String authorId, String authorName,
                                     ResponseStatus status, int version,
                                     OffsetDateTime createdAt, OffsetDateTime updatedAt) {

    public static ResponseRecordResponse from(ResponseRecord r) {
        return new ResponseRecordResponse(String.valueOf(r.getId()), String.valueOf(r.getIncidentId()),
                r.getMachineId(), r.getTitle(), r.getInspectionNote(), r.getCause(), r.getActionNote(),
                r.getAnalysisId() == null ? null : String.valueOf(r.getAnalysisId()),
                String.valueOf(r.getAuthorId()), r.getAuthorName(),
                r.getStatus(), r.getVersion(), r.getCreatedAt(), r.getUpdatedAt());
    }
}