package com.lineye.lineye_be.machine.dto;

import java.time.OffsetDateTime;

public record TestSessionListItem(
        String id,
        String alertId,
        String status,
        int targetCount,
        int completedCount,
        int okCount,
        int spcAbnormalCount,
        int unevaluatedCount,
        OffsetDateTime startedAt,
        OffsetDateTime endedAt,
        boolean eligibleForResume
) {
}
