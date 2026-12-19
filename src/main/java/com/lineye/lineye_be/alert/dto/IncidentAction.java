package com.lineye.lineye_be.alert.dto;

// A08 allowedActions 값. 구현된 API의 행동만 넣는다
public enum IncidentAction {
    CLAIM,          // A09 접수: 생산 담당자, NEW 대응 건
    WRITE_RESPONSE  // A18 조치 기록 작성: 담당자 본인, IN_PROGRESS, 진행 중 조치 기록 없음
}