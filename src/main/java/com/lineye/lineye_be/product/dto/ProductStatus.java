package com.lineye.lineye_be.product.dto;

// 제품 품질 상태. APPROVED·SCRAPPED는 끝난 상태(더 바꿀 수 없음)
public enum ProductStatus {
    WAITING,  // 좌우 체결 대기
    READY,    // 좌우 완료·정상
    HOLD,     // 보류 (자동 또는 품질 담당자)
    APPROVED, // 사용 승인
    SCRAPPED  // 폐기
}