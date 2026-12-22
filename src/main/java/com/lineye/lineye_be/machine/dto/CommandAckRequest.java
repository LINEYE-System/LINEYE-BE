package com.lineye.lineye_be.machine.dto;

import jakarta.validation.constraints.*;

import java.time.OffsetDateTime;

public record CommandAckRequest(

        @NotBlank
        @Pattern(regexp = "APPLIED|FAILED")
        String status,

        @NotBlank
        @Pattern(regexp = "RUNNING|STOPPED|TEST_RUNNING|FAULT_STOPPED")
        String reportedState,

        @NotNull
        OffsetDateTime reportedAt,

        String reason
) {
}