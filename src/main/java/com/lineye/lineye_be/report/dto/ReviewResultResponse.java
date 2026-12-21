package com.lineye.lineye_be.report.dto;

import com.lineye.lineye_be.alert.dto.IncidentDetailResponse;

// A36 응답: 검토한 조치 기록과 상태가 바뀐 대응 건
public record ReviewResultResponse(ResponseRecordResponse response,
                                   IncidentDetailResponse.IncidentInfo incident) {
}