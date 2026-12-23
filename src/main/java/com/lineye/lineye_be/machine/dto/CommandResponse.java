package com.lineye.lineye_be.machine.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

public record CommandResponse(
        String commandId,
        String status,
        @JsonInclude(JsonInclude.Include.NON_NULL) String testSessionId
) {
}
