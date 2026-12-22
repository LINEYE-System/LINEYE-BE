package com.lineye.lineye_be.alert.dto;

import com.lineye.lineye_be.ai.dto.AnalysisListItem;
import com.lineye.lineye_be.report.dto.ResponseListItem;

import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;

// A08 대응 건 상세 응답
public record IncidentDetailResponse(IncidentInfo incident,
                                     List<AlertItem> alerts,
                                     List<RunItem> runs,
                                     long relatedProductCount,
                                     List<ResponseListItem> responses,  // 삭제되지 않은 조치 기록 (A17 목록과 같은 모양)
                                     List<AnalysisListItem> analyses,   // 이 대응 건의 AI 분석 (A23 목록과 같은 모양)
                                     List<DecisionItem> productionDecisions,  // 생산 지속 판단 이력 (판단 순서)
                                     List<IncidentAction> allowedActions) {

    public record IncidentInfo(String id, String machineId, IncidentStatus status,
                               String assigneeId, String assigneeName,
                               OffsetDateTime firstAt, OffsetDateTime lastAt, OffsetDateTime closedAt,
                               String closedBy, String closedByName, String closeReason,
                               int version) {

        public static IncidentInfo from(Incident i) {
            return new IncidentInfo(String.valueOf(i.getId()), i.getMachineId(), i.getStatus(),
                    i.getAssigneeId() == null ? null : String.valueOf(i.getAssigneeId()), i.getAssigneeName(),
                    i.getFirstAt(), i.getLastAt(), i.getClosedAt(),
                    i.getClosedBy() == null ? null : String.valueOf(i.getClosedBy()), i.getClosedByName(),
                    i.getCloseReason(), i.getVersion());
        }
    }

    public record DecisionItem(String id, String actorId, String actorName, String reason,
                               OffsetDateTime decidedAt) {

        public static DecisionItem from(ProductionDecision d) {
            return new DecisionItem(String.valueOf(d.id()), String.valueOf(d.actorId()), d.actorName(),
                    d.reason(), d.decidedAt());
        }
    }

    public record AlertItem(String id, String runId, AlertType type, List<String> metrics,
                            OffsetDateTime occurredAt) {

        public static AlertItem from(Alert a) {
            List<String> metrics = a.getMetrics() == null ? List.of() : Arrays.asList(a.getMetrics().split(","));
            return new AlertItem(String.valueOf(a.getId()), a.getRunId(), a.getType(), metrics, a.getOccurredAt());
        }
    }

    public record RunItem(String runId, String productId, String position, OffsetDateTime endedAt,
                          String result, String spcStatus) {

        public static RunItem from(RunSummary r) {
            return new RunItem(r.getRunId(), r.getProductId(), r.getPosition(), r.getEndedAt(),
                    r.getResult(), r.getSpcStatus());
        }
    }
}