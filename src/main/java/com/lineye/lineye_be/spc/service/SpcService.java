package com.lineye.lineye_be.spc.service;

import com.lineye.lineye_be.global.error.BusinessException;
import com.lineye.lineye_be.global.error.ErrorCode;
import com.lineye.lineye_be.ingest.dto.TighteningRunRequest;
import com.lineye.lineye_be.spc.dto.PreviousSpcValue;
import com.lineye.lineye_be.spc.dto.SpcBaseline;
import com.lineye.lineye_be.spc.dto.SpcChartCondition;
import com.lineye.lineye_be.spc.dto.SpcChartResponse;
import com.lineye.lineye_be.spc.dto.SpcChartResponse.Point;
import com.lineye.lineye_be.spc.dto.SpcEvaluationResult;
import com.lineye.lineye_be.spc.dto.SpcEvaluationResult.MetricEvaluation;
import com.lineye.lineye_be.spc.dto.SpcMetric;
import com.lineye.lineye_be.spc.dto.SpcStatus;
import com.lineye.lineye_be.spc.mapper.SpcMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class SpcService {

    private final SpcMapper spcMapper;

    @Transactional(readOnly = true)
    public SpcChartResponse getChart(String machineId, SpcChartCondition condition) {
        if (condition.from() != null && condition.to() != null
                && !condition.from().isBefore(condition.to())) {
            throw BusinessException.invalidField("from", "시작 시각은 끝 시각보다 앞이어야 합니다.");
        }

        String programKey = spcMapper.findProgramKey(machineId)
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.NOT_FOUND, "등록되지 않은 설비입니다."));

        SpcBaseline baseline = spcMapper.findLatestBaselines(programKey, condition.position())
                .stream()
                .filter(item -> item.metric() == condition.metric())
                .findFirst()
                .orElse(null);

        if (baseline == null) {
            return new SpcChartResponse(null, List.of(), 0);
        }

        List<Point> points = spcMapper.findChartPoints(
                machineId, programKey, baseline.id(), condition);

        long evaluatedCount = points.stream()
                .filter(point -> point.iSignal() != null)
                .count();

        return new SpcChartResponse(
                SpcChartResponse.Baseline.from(baseline),
                points,
                evaluatedCount
        );
    }

    @Transactional(readOnly = true)
    public SpcEvaluationResult evaluate(
            TighteningRunRequest request,
            String programKey
    ) {

        Map<SpcMetric, SpcBaseline> baselines =
                new EnumMap<>(SpcMetric.class);

        for (SpcBaseline baseline :
                spcMapper.findLatestBaselines(programKey, request.position())) {
            baselines.put(baseline.metric(), baseline);
        }

        Map<SpcMetric, PreviousSpcValue> previousValues =
                new EnumMap<>(SpcMetric.class);

        for (PreviousSpcValue previous :
                spcMapper.findPreviousValues(request, programKey)) {
            previousValues.put(previous.metric(), previous);
        }

        List<MetricEvaluation> evaluations = new ArrayList<>();

        for (SpcMetric metric : SpcMetric.values()) {
            evaluations.add(evaluateMetric(
                    metric,
                    getValue(request, metric),
                    baselines.get(metric),
                    previousValues.get(metric)
            ));
        }

        return new SpcEvaluationResult(
                determineStatus(evaluations),
                evaluations
        );
    }

    private MetricEvaluation evaluateMetric(
            SpcMetric metric,
            BigDecimal value,
            SpcBaseline baseline,
            PreviousSpcValue previous
    ) {

        if (baseline == null) {
            return new MetricEvaluation(
                    metric, null, value, null,
                    SpcStatus.NOT_EVALUATED,
                    SpcStatus.NOT_EVALUATED,
                    "SPC 기준값 없음"
            );
        }

        if (value == null) {
            return new MetricEvaluation(
                    metric, baseline.id(), null, null,
                    SpcStatus.NOT_EVALUATED,
                    SpcStatus.NOT_EVALUATED,
                    "측정값 결측"
            );
        }

        SpcStatus iSignal = evaluateI(value, baseline);

        if (previous == null
                || previous.value() == null
                || !Objects.equals(previous.baselineId(), baseline.id())) {

            return new MetricEvaluation(
                    metric, baseline.id(), value, null,
                    iSignal,
                    SpcStatus.NOT_EVALUATED,
                    "비교 가능한 직전 측정값 없음"
            );
        }

        BigDecimal mrValue = value.subtract(previous.value()).abs();
        SpcStatus mrSignal = evaluateMR(mrValue, baseline);

        return new MetricEvaluation(
                metric,
                baseline.id(),
                value,
                mrValue,
                iSignal,
                mrSignal,
                null
        );
    }

    private SpcStatus evaluateI(
            BigDecimal value,
            SpcBaseline baseline
    ) {

        if (value.compareTo(baseline.iLcl()) < 0
                || value.compareTo(baseline.iUcl()) > 0) {
            return SpcStatus.ABNORMAL;
        }

        return SpcStatus.NORMAL;
    }

    private SpcStatus evaluateMR(
            BigDecimal mrValue,
            SpcBaseline baseline
    ) {

        if (mrValue.compareTo(baseline.mrUcl()) > 0) {
            return SpcStatus.ABNORMAL;
        }

        return SpcStatus.NORMAL;
    }

    private SpcStatus determineStatus(
            List<MetricEvaluation> evaluations
    ) {

        boolean abnormal = evaluations.stream()
                .anyMatch(evaluation ->
                        evaluation.iSignal() == SpcStatus.ABNORMAL
                                || evaluation.mrSignal() == SpcStatus.ABNORMAL);

        if (abnormal) {
            return SpcStatus.ABNORMAL;
        }

        boolean notEvaluated = evaluations.stream()
                .anyMatch(evaluation ->
                        evaluation.iSignal() == SpcStatus.NOT_EVALUATED);

        if (notEvaluated) {
            return SpcStatus.NOT_EVALUATED;
        }

        return SpcStatus.NORMAL;
    }

    private BigDecimal getValue(
            TighteningRunRequest request,
            SpcMetric metric
    ) {

        BigDecimal value = switch (metric) {
            case FINAL_TORQUE -> request.finalTorqueNm();
            case FINAL_ANGLE -> request.finalAngleDeg();
            case TOTAL_TIME -> request.totalTimeSec();
        };

        // DB의 DECIMAL(18, 6)과 동일한 정밀도로 비교한다.
        return value == null
                ? null
                : value.setScale(6, RoundingMode.HALF_UP);
    }

    @Transactional
    public void saveEvaluations(
            String runId,
            SpcEvaluationResult result
    ) {

        spcMapper.insertEvaluations(
                runId,
                result.evaluations()
        );
    }
}
