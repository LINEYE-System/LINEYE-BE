package com.lineye.lineye_be.report.dto;

import com.fasterxml.jackson.annotation.JsonUnwrapped;

import java.util.List;

// A19 상세 응답: 조치 기록 칸들(평평하게 펼침) + 검토 이력
public record ResponseDetailResponse(@JsonUnwrapped ResponseRecordResponse record,
                                     List<ReviewHistoryItem> reviews) {
}