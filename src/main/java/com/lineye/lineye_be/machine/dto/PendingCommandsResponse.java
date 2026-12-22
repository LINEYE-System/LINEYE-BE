package com.lineye.lineye_be.machine.dto;

import java.util.List;

public record PendingCommandsResponse(
        List<PendingCommand> pendingCommands
) {
}