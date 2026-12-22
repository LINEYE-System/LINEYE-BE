package com.lineye.lineye_be.ingest.dto;

public record ExistingRun(
        String machineId,
        String payloadHash
) {
}