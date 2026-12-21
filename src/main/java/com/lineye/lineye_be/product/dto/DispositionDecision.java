package com.lineye.lineye_be.product.dto;

// A16 처리 결정. 자동 폐기는 없고 품질 담당자가 근거와 함께 고른다
public enum DispositionDecision {
    APPROVE, // 사용 승인 → APPROVED
    SCRAP    // 폐기 → SCRAPPED
}