package com.lineye.lineye_be.alert.dto;

// A08 allowedActions 값. 구현된 API의 행동만 넣는다
public enum IncidentAction {
    CLAIM,          // A09 접수: 생산 담당자, NEW 대응 건
    WRITE_RESPONSE, // A18 조치 기록 작성: 담당자 본인, IN_PROGRESS, 진행 중 조치 기록 없음
    REVIEW_RESPONSE, // A36 보고 검토: 품질 담당자, SUBMITTED (검토할 기록은 responses[]의 SUBMITTED)
    LINK_PRODUCTS,   // A42 영향 제품 연결·보류: 품질 담당자, 종료(CLOSED) 전
    ANALYZE,         // A22 AI 분석 요청: 생산 담당자, 종료(CLOSED) 전
    CLOSE,           // A10 종료: 품질 담당자, REVIEWED (나머지 종료 조건은 요청 때 검사해 409로 알림)
    CONTINUE_PRODUCTION // A40 생산 지속 판단: 품질 담당자, 종료(CLOSED) 전, 설비가 실제 가동 중
}