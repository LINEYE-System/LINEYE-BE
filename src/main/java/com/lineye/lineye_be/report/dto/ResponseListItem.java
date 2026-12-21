package com.lineye.lineye_be.report.dto;

import java.time.OffsetDateTime;

// 목록 한 줄 (A17, A08 responses[]). 본문(점검·원인·조치)은 상세(A19)에서 본다
public record ResponseListItem(String id, String alertId, String machineId, String title,
                               String authorId, String authorName, ResponseStatus status,
                               OffsetDateTime createdAt, OffsetDateTime updatedAt) {

    public static ResponseListItem from(ResponseRecord r) {
        return new ResponseListItem(String.valueOf(r.getId()), String.valueOf(r.getIncidentId()),
                r.getMachineId(), r.getTitle(), String.valueOf(r.getAuthorId()), r.getAuthorName(),
                r.getStatus(), r.getCreatedAt(), r.getUpdatedAt());
    }
}