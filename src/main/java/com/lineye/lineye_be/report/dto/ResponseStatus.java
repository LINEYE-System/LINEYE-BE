package com.lineye.lineye_be.report.dto;

// 조치 기록(보고) 상태: DRAFT → SUBMITTED → APPROVED / REJECTED, REJECTED → SUBMITTED
public enum ResponseStatus {
    DRAFT, SUBMITTED, APPROVED, REJECTED
}