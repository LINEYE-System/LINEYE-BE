package com.lineye.lineye_be.ai.dto;

// AI 분석 상태: 요청 중(PENDING) → 성공(SUCCESS) 또는 실패(FAILED)
public enum AnalysisStatus {
    PENDING, SUCCESS, FAILED
}