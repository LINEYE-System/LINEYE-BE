package com.lineye.lineye_be.machine.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class MachineCommand {

    private Long id;
    private String machineId;
    private Long incidentId;
    private Long testSessionId;
    private Long requestedBy;
    private String command;
    private String status;
    private String reason;
    private int requestedVersion;
    private String ackHash;
}
