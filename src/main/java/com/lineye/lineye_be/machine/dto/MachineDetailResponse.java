package com.lineye.lineye_be.machine.dto;

import java.time.OffsetDateTime;

public record MachineDetailResponse(
        String id,
        String name,
        String reportedState,
        OffsetDateTime reportedAt,
        OffsetDateTime lastSeenAt,
        int version
) {
}
