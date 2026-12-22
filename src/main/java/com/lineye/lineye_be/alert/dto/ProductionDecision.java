package com.lineye.lineye_be.alert.dto;

import java.time.OffsetDateTime;

// 생산 지속 판단 한 건 (production_decision 테이블 + 판단자 이름)
public record ProductionDecision(Long id, Long actorId, String actorName, String reason, OffsetDateTime decidedAt) {
}