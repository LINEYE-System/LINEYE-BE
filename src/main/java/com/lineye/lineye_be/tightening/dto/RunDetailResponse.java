package com.lineye.lineye_be.tightening.dto;

import com.lineye.lineye_be.alert.dto.Alert;
import com.lineye.lineye_be.alert.dto.AlertType;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;

public record RunDetailResponse(
        RunResponse run,
        List<StepItem> steps,
        List<EvaluationItem> evaluations,
        List<AlertItem> alerts
) {

    public record StepItem(
            int stepNo,
            String name,
            String result,
            BigDecimal torqueNm,
            BigDecimal angleDeg,
            BigDecimal timeSec
    ) {
    }

    public record EvaluationItem(
            String metric,
            String baselineId,
            BigDecimal value,
            BigDecimal mrValue,
            String iSignal,
            String mrSignal,
            String reason
    ) {
    }

    public record AlertItem(
            String id,
            String incidentId,
            String runId,
            AlertType type,
            List<String> metrics,
            OffsetDateTime occurredAt
    ) {

        public static AlertItem from(Alert alert) {

            List<String> metrics = alert.getMetrics() == null
                    ? List.of()
                    : Arrays.asList(alert.getMetrics().split(","));

            return new AlertItem(
                    String.valueOf(alert.getId()),
                    String.valueOf(alert.getIncidentId()),
                    alert.getRunId(),
                    alert.getType(),
                    metrics,
                    alert.getOccurredAt()
            );
        }
    }
}