package com.lineye.lineye_be.ai.dto;

import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

// AI 분석 한 건 (ai_analysis + 요청자 이름). contextSnapshot·response는 JSON 글자 그대로
@Getter
@Setter
public class Analysis {
    private Long id;
    private String machineId;
    private Long incidentId;
    private Long requesterId;
    private String requesterName;
    private String position;
    private int sampleLimit;
    private String question;
    private String contextSnapshot;
    private AnalysisStatus status;
    private String response;
    private String summary;      // 목록용: response의 summary만 SQL에서 꺼낸 값
    private String errorCode;
    private OffsetDateTime createdAt;
    private OffsetDateTime completedAt;
}