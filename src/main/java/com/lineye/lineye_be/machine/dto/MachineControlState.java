package com.lineye.lineye_be.machine.dto;

public record MachineControlState(
        String id,
        String reportedState,
        int version
) {
}