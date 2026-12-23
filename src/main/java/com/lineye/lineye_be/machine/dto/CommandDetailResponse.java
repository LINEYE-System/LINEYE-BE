package com.lineye.lineye_be.machine.dto;

import java.time.OffsetDateTime;

public record CommandDetailResponse(
        String commandId,
        String command,
        String status,
        OffsetDateTime requestedAt,
        OffsetDateTime ackAt,
        String reportedState,
        String failureReason
) {
}