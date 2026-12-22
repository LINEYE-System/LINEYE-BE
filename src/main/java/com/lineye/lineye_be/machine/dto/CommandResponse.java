package com.lineye.lineye_be.machine.dto;

public record CommandResponse(
        String commandId,
        String status
) {
}