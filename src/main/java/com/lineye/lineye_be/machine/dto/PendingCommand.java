package com.lineye.lineye_be.machine.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

public record PendingCommand(
        String commandId,
        String command,
        @JsonInclude(JsonInclude.Include.NON_NULL) String testSessionId,
        @JsonInclude(JsonInclude.Include.NON_NULL) Integer targetCount
) {
}
