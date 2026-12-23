package com.lineye.lineye_be.machine.dto;

import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

@Getter
@Setter
public class TestSession {
    private Long id;
    private String machineId;
    private Long incidentId;
    private Long requestedBy;
    private String status;
    private int targetCount;
    private OffsetDateTime startedAt;
    private OffsetDateTime endedAt;
    private boolean stopConfirmed;
}
