package com.lineye.lineye_be.alert.dto;

import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

// 개별 경보 한 건 (alert 테이블)
@Getter
@Setter
public class Alert {
    private Long id;
    private Long incidentId;
    private String runId;
    private AlertType type;
    private String metrics; // "FINAL_TORQUE,TOTAL_TIME" 처럼 쉼표로 이어진 값
    private OffsetDateTime occurredAt;
}