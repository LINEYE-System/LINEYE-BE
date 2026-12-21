package com.lineye.lineye_be.ai.dto;

// 분석 요청 검사용: 대응 건의 설비와 상태만 (alert 패키지를 쓰지 않으려고 따로 읽음)
public record IncidentState(String machineId, String status) {
}