package com.lineye.lineye_be.machine.dto;

import jakarta.validation.constraints.*;

public record CommandRequest(

        @NotBlank
        @Pattern(regexp = "START|STOP")
        String command,

        @NotBlank
        String reason,

        @NotNull
        @PositiveOrZero
        Integer version
) {
}