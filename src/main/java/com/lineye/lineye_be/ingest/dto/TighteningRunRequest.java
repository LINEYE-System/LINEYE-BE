package com.lineye.lineye_be.ingest.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

public record TighteningRunRequest(

        @NotBlank
        @Pattern(regexp = "[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}")
        String eventId,

        @NotBlank
        @Size(max = 20)
        String machineId,

        @NotBlank
        @Size(max = 80)
        String productId,

        @NotNull
        @Positive
        Long sequence,

        @NotBlank
        @Pattern(regexp = "L|R")
        String position,

        @NotBlank
        @Pattern(regexp = "PRODUCTION|TEST")
        String mode,

        @Positive
        Long testSessionId,

        @NotNull
        OffsetDateTime startedAt,

        @NotNull
        OffsetDateTime endedAt,

        @NotBlank
        @Pattern(regexp = "OK|NOK")
        String result,

        BigDecimal finalTorqueNm,

        BigDecimal finalAngleDeg,

        @PositiveOrZero
        BigDecimal totalTimeSec,

        @NotEmpty
        @Size(max = 4)
        List<@NotNull @Valid StepRequest> steps
) {
}