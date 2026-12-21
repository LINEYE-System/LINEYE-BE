package com.lineye.lineye_be.product.dto;

// quality_event.event_type 값. AUTO_HOLD·READY는 설비 수집(A00)이 자동으로 남긴다
public enum QualityEventType {
    AUTO_HOLD,   // 자동 보류 (NOK·SPC 이상)
    MANUAL_HOLD, // 품질 담당자 보류 (A14, A42)
    READY,       // 좌우 완료·정상
    INSPECT,     // 모의 외부 검사 기록 (A15)
    APPROVE,     // 사용 승인 (A16)
    SCRAP        // 폐기 (A16)
}