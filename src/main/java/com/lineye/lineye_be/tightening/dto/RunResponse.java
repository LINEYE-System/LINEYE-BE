package com.lineye.lineye_be.tightening.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record RunResponse(
        String runId,
        String machineId,
        String productId,
        long sequence,
        String position,
        String mode,
        String testSessionId,
        OffsetDateTime startedAt,
        OffsetDateTime endedAt,
        OffsetDateTime receivedAt,
        String result,
        BigDecimal finalTorqueNm,
        BigDecimal finalAngleDeg,
        BigDecimal totalTimeSec,
        String spcStatus
) {
}
