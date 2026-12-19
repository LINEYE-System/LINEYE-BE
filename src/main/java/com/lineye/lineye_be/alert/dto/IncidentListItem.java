package com.lineye.lineye_be.alert.dto;

import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;

public record IncidentListItem(String id, String machineId, IncidentStatus status,
                               String assigneeId, String assigneeName,
                               int alertCount, List<AlertType> alertTypes,
                               OffsetDateTime firstAt, OffsetDateTime lastAt, int version) {

    public static IncidentListItem from(IncidentSummary s) {
        List<AlertType> types = s.getAlertTypes() == null ? List.of()
                : Arrays.stream(s.getAlertTypes().split(",")).map(AlertType::valueOf).toList();
        return new IncidentListItem(String.valueOf(s.getId()), s.getMachineId(), s.getStatus(),
                s.getAssigneeId() == null ? null : String.valueOf(s.getAssigneeId()), s.getAssigneeName(),
                s.getAlertCount(), types, s.getFirstAt(), s.getLastAt(), s.getVersion());
    }
}
