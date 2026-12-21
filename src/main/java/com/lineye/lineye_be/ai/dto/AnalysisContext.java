package com.lineye.lineye_be.ai.dto;

import com.fasterxml.jackson.annotation.JsonRawValue;

import java.time.OffsetDateTime;
import java.util.List;

// AI에게 보내는 근거 자료 (ai_analysis.context_snapshot의 모양). 숨은 원인 라벨은 넣지 않는다
public record AnalysisContext(String machineId, String position, int limit, String incidentId, int runCount,
                              List<MetricSummary> metrics, List<StepSummary> steps, List<RunItem> runs,
                              List<AlertItem> alerts, List<HistoryItem> history) {

    // SPC 지표 하나: 정상 기준(실험 정상 표본으로 만든 관리한계)과 최근 값 비교
    public record MetricSummary(String metric, String unit, Baseline baseline, Recent recent) {
    }

    public record Baseline(Double cl, Double ucl, Double lcl, Double mrUcl) {
    }

    public record Recent(int count, int missing, Double mean, Double min, Double max,
                         int iAbnormal, int mrAbnormal) {
    }

    // 체결 단계별 평균 (최근 작업 기준)
    public record StepSummary(int stepNo, String name, int count, int nokCount,
                              Double torqueMean, Double angleMean, Double timeMean) {
    }

    // 최근 작업 하나 (오래된 것부터)
    public record RunItem(long sequence, OffsetDateTime endedAt, String result, String spcStatus,
                          Double finalTorqueNm, Double finalAngleDeg, Double totalTimeSec) {
    }

    // metrics는 DB의 JSON 배열 글자를 그대로 JSON에 넣는다
    public record AlertItem(String type, @JsonRawValue String metrics, OffsetDateTime occurredAt) {
    }

    // 같은 설비의 승인된 조치 기록
    public record HistoryItem(String title, String cause, String actionNote) {
    }
}