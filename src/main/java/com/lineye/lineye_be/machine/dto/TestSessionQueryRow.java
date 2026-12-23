package com.lineye.lineye_be.machine.dto;

import java.time.OffsetDateTime;

// 조회 전용 행. 제어 명령에서 잠그고 갱신하는 TestSession과 구분한다.
public record TestSessionQueryRow(
        Long id,
        Long incidentId,
        String status,
        int targetCount,
        int completedCount,
        int okCount,
        int spcAbnormalCount,
        int unevaluatedCount,
        OffsetDateTime startedAt,
        OffsetDateTime endedAt,
        OffsetDateTime createdAt,
        String checksJson
) {
    public TestSessionListItem toListItem(boolean eligibleForResume) {
        return new TestSessionListItem(id.toString(), incidentId.toString(), status,
                targetCount, completedCount, okCount, spcAbnormalCount, unevaluatedCount,
                startedAt, endedAt, eligibleForResume);
    }
}
