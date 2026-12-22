package com.lineye.lineye_be.tightening.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.OffsetDateTime;

public record RunSearchCondition(
        @Size(min = 1, max = 20) String machineId,
        @Size(min = 1, max = 80) String productId,
        @Size(min = 1, max = 36) String runId,
        @Pattern(regexp = "L|R") String position,
        @Pattern(regexp = "OK|NOK") String result,
        @Pattern(regexp = "NORMAL|ABNORMAL|NOT_EVALUATED") String spcStatus,
        @Pattern(regexp = "PRODUCTION|TEST") String mode,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime from,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime to
) {
    public RunSearchCondition {
        mode = mode == null ? "PRODUCTION" : mode;
    }
}
