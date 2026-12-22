package com.lineye.lineye_be.alert.dto;

import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

// 대응 건 한 건 (incident 테이블 + 담당자 이름)
@Getter
@Setter
public class Incident {
    private Long id;
    private String machineId;
    private IncidentStatus status;
    private Long assigneeId;
    private String assigneeName;
    private OffsetDateTime firstAt;
    private OffsetDateTime lastAt;
    private OffsetDateTime closedAt;
    private Long closedBy;
    private String closedByName;
    private String closeReason;
    private int version;
}