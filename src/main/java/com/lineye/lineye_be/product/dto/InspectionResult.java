package com.lineye.lineye_be.product.dto;

// 모의 외부 검사 결과. INCONCLUSIVE(판단 불가)는 승인·폐기 근거가 되지 않는다
public enum InspectionResult {
    PASS,
    FAIL,
    INCONCLUSIVE
}