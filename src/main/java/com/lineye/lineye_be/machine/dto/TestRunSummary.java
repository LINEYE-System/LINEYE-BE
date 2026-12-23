package com.lineye.lineye_be.machine.dto;

import java.time.OffsetDateTime;

public record TestRunSummary(
        int completedCount,
        int okCount,
        int spcAbnormalCount,
        int unevaluatedCount,
        OffsetDateTime lastEndedAt
) {
    public boolean isPassed(int targetCount) {
        return completedCount == targetCount && okCount == targetCount
                && spcAbnormalCount == 0 && unevaluatedCount == 0;
    }
}
