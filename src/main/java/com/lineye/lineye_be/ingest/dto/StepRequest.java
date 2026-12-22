package com.lineye.lineye_be.ingest.dto;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

public record StepRequest(

        @NotNull
        @Min(1)
        @Max(4)
        Integer stepNo,

        @NotBlank
        @Size(max = 100)
        String name,

        @NotBlank
        @Pattern(regexp = "OK|NOK")
        String result,

        BigDecimal torqueNm,

        BigDecimal angleDeg,

        @PositiveOrZero
        BigDecimal timeSec
) {
}