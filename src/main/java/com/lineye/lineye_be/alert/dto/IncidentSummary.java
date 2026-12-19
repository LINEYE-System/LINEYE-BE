package com.lineye.lineye_be.alert.dto;

import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

@Getter
@Setter
public class IncidentSummary {
    private Long id;
    private String machineId;
    private IncidentStatus status;
    private Long assigneeId;
    private String assigneeName;
    private int alertCount;
    private String alertTypes; // "NOK,SPC" 처럼 쉼표로 이어진 값
    private OffsetDateTime firstAt;
    private OffsetDateTime lastAt;
    private int version;
}
