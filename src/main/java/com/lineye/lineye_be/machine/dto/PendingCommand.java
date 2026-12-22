package com.lineye.lineye_be.machine.dto;

public record PendingCommand(
        String commandId,
        String command
) {
}