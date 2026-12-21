package com.lineye.lineye_be.ai.service;

import com.lineye.lineye_be.ai.dto.AnalysisContext;
import com.lineye.lineye_be.ai.dto.AnalysisContext.Baseline;
import com.lineye.lineye_be.ai.dto.AnalysisContext.MetricSummary;
import com.lineye.lineye_be.ai.dto.AnalysisContext.Recent;
import com.lineye.lineye_be.ai.dto.AnalysisContext.RunItem;
import com.lineye.lineye_be.ai.dto.AnalysisResult;
import com.lineye.lineye_be.ai.dto.ContextQuery;
import com.lineye.lineye_be.ai.dto.MetricBaseline;
import com.lineye.lineye_be.ai.dto.MetricSignal;
import com.lineye.lineye_be.ai.mapper.AnalysisContextMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

// AI에게 보낼 근거 자료를 DB에서 모으고, 화면에 보일 숫자 근거(evidence)를 계산한다. AI는 부르지 않는다
@Component
@RequiredArgsConstructor
public class AnalysisContextCollector {

    // SPC 지표 3개: 단위와 작업에서 값을 꺼내는 방법
    private enum Metric {
        FINAL_TORQUE("Nm", RunItem::finalTorqueNm),
        FINAL_ANGLE("deg", RunItem::finalAngleDeg),
        TOTAL_TIME("s", RunItem::totalTimeSec);

        private final String unit;
        private final Function<RunItem, Double> value;

        Metric(String unit, Function<RunItem, Double> value) {
            this.unit = unit;
            this.value = value;
        }
    }

    private final AnalysisContextMapper contextMapper;

    // 조회 여러 번이 같은 시점의 DB를 보도록 한 트랜잭션으로 묶는다 (중간에 새 작업이 들어와도 섞이지 않음)
    @Transactional(readOnly = true)
    public AnalysisContext collect(String machineId, String position, int limit, Long incidentId) {
        ContextQuery query = new ContextQuery(machineId, position, limit);
        List<RunItem> runs = contextMapper.findRuns(query);
        Map<String, MetricBaseline> baselines = contextMapper.findBaselines(query).stream()
                .collect(Collectors.toMap(MetricBaseline::metric, b -> b));
        Map<String, MetricSignal> signals = contextMapper.countSignals(query).stream()
                .collect(Collectors.toMap(MetricSignal::metric, s -> s));

        List<MetricSummary> metrics = Arrays.stream(Metric.values())
                .map(m -> summarize(m, runs, baselines.get(m.name()), signals.get(m.name())))
                .toList();

        return new AnalysisContext(machineId, position, limit,
                incidentId == null ? null : String.valueOf(incidentId), runs.size(),
                metrics, contextMapper.summarizeSteps(query), runs,
                contextMapper.findAlerts(query), contextMapper.findHistory(machineId));
    }

    // 지표마다 기준 평균(CL)과 최근 평균, 이상·결측 건수를 한 줄로 (AI가 아니라 서버가 계산한 숫자)
    public List<AnalysisResult.Evidence> evidence(AnalysisContext context) {
        return context.metrics().stream()
                .map(m -> new AnalysisResult.Evidence(m.metric(),
                        m.baseline() == null ? null : m.baseline().cl(),
                        m.recent().mean(), note(m)))
                .toList();
    }

    private MetricSummary summarize(Metric metric, List<RunItem> runs, MetricBaseline baseline, MetricSignal signal) {
        List<Double> values = runs.stream().map(metric.value).filter(Objects::nonNull).toList();
        Double mean = values.isEmpty() ? null
                : round(values.stream().mapToDouble(Double::doubleValue).average().orElseThrow());
        Double min = values.stream().min(Double::compare).orElse(null);
        Double max = values.stream().max(Double::compare).orElse(null);
        Recent recent = new Recent(values.size(), runs.size() - values.size(), mean, min, max,
                signal == null ? 0 : signal.iAbnormal(), signal == null ? 0 : signal.mrAbnormal());
        Baseline base = baseline == null ? null : baseline.toBaseline();
        return new MetricSummary(metric.name(), metric.unit, base, recent);
    }

    private String note(MetricSummary m) {
        Recent r = m.recent();
        if (r.count() == 0) {
            return "최근 값 없음";
        }
        List<String> parts = new ArrayList<>();
        if (m.baseline() == null) {
            parts.add("기준 없음");
        }
        if (r.iAbnormal() > 0) {
            parts.add("관리한계 이탈 " + r.iAbnormal() + "건");
        }
        if (r.mrAbnormal() > 0) {
            parts.add("MR 이상 " + r.mrAbnormal() + "건");
        }
        if (r.missing() > 0) {
            parts.add("결측 " + r.missing() + "건");
        }
        return parts.isEmpty() ? "기준 안" : String.join(", ", parts);
    }

    private static Double round(double v) {
        return Math.round(v * 10000) / 10000.0;
    }
}