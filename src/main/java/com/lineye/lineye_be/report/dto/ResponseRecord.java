package com.lineye.lineye_be.report.dto;

import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

// 조치 기록 한 건 (response_record + 대응 건의 설비 + 작성자 이름)
@Getter
@Setter
public class ResponseRecord {
    private Long id;
    private Long incidentId;
    private String machineId;
    private Long authorId;
    private String authorName;
    private Long analysisId;
    private String title;
    private String inspectionNote;
    private String cause;
    private String actionNote;
    private ResponseStatus status;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
    private int version;
}