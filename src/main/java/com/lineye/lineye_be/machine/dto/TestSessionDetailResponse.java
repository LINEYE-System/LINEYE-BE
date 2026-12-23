package com.lineye.lineye_be.machine.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

public record TestSessionDetailResponse(
        SessionInfo session,
        String status,
        int targetCount,
        int completedCount,
        int okCount,
        int spcAbnormalCount,
        int unevaluatedCount,
        List<Check> checks,
        BeforeAfter beforeAfter,
        boolean eligibleForResume
) {
    public record SessionInfo(String id, String alertId, OffsetDateTime startedAt, OffsetDateTime endedAt) {
    }

    public record Check(String name, Boolean passed, String detail) {
    }

    public record MetricComparison(BigDecimal before, BigDecimal after) {
    }

    public record BeforeAfter(MetricComparison finalTorqueNm, MetricComparison finalAngleDeg,
                              MetricComparison totalTimeSec) {
        public static BeforeAfter from(TestMeasurementAverages before, TestMeasurementAverages after) {
            return new BeforeAfter(new MetricComparison(before.finalTorqueNm(), after.finalTorqueNm()),
                    new MetricComparison(before.finalAngleDeg(), after.finalAngleDeg()),
                    new MetricComparison(before.totalTimeSec(), after.totalTimeSec()));
        }
    }
}
