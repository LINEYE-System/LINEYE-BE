package com.lineye.lineye_be.alert.dto;

public record IncidentResponse(IncidentDetailResponse.IncidentInfo incident) {

    public static IncidentResponse from(Incident incident) {
        return new IncidentResponse(IncidentDetailResponse.IncidentInfo.from(incident));
    }
}