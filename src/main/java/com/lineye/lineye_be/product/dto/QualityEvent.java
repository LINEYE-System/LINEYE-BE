package com.lineye.lineye_be.product.dto;

import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

// 품질 상태 변경 이력 한 건. 자동 처리(AUTO_HOLD·READY)는 actor가 없다
@Getter
@Setter
public class QualityEvent {
    private Long id;
    private String eventType;
    private String fromStatus;
    private String toStatus;
    private String reason;
    private Long actorId;
    private String actorName;
    private Long incidentId;
    private Long inspectionId;
    private OffsetDateTime occurredAt;
}