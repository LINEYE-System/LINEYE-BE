package com.lineye.lineye_be.ingest.dto;

public record ProductIdentity(
        String machineId,
        String mode,
        Long testSessionId
) {
}