package com.lineye.lineye_be.ai.dto;

// 근거 자료를 모을 범위: 설비·위치의 최근 정규 생산 작업 limit건
public record ContextQuery(String machineId, String position, int limit) {
}