package com.lineye.lineye_be.spc.dto;

import java.math.BigDecimal;
import java.util.List;

public record SpcEvaluationResult(
        SpcStatus status,
        List<MetricEvaluation> evaluations
) {

    public record MetricEvaluation(
            SpcMetric metric,
            Long baselineId,
            BigDecimal value,
            BigDecimal mrValue,
            SpcStatus iSignal,
            SpcStatus mrSignal,
            String reason
    ) {
    }
}
