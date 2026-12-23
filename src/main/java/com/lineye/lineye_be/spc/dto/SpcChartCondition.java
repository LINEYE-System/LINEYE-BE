package com.lineye.lineye_be.spc.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.OffsetDateTime;

public record SpcChartCondition(
        @NotBlank @Pattern(regexp = "L|R") String position,
        @NotNull SpcMetric metric,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime from,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime to,
        @Min(1) @Max(1000) Integer limit,
        @Pattern(regexp = "PRODUCTION|TEST") String mode
) {
    public SpcChartCondition {
        limit = limit == null ? 100 : limit;
        mode = mode == null ? "PRODUCTION" : mode;
    }
}
