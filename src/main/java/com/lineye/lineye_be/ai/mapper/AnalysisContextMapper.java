package com.lineye.lineye_be.ai.mapper;

import com.lineye.lineye_be.ai.dto.AnalysisContext;
import com.lineye.lineye_be.ai.dto.ContextQuery;
import com.lineye.lineye_be.ai.dto.MetricBaseline;
import com.lineye.lineye_be.ai.dto.MetricSignal;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

// AI 근거 자료 조회. 모두 같은 "최근 작업 limit건" 범위를 쓴다
@Mapper
public interface AnalysisContextMapper {

    List<AnalysisContext.RunItem> findRuns(ContextQuery query);

    List<MetricBaseline> findBaselines(ContextQuery query);

    List<MetricSignal> countSignals(ContextQuery query);

    List<AnalysisContext.StepSummary> summarizeSteps(ContextQuery query);

    List<AnalysisContext.AlertItem> findAlerts(ContextQuery query);

    List<AnalysisContext.HistoryItem> findHistory(String machineId);
}