package com.lineye.lineye_be.product.dto;

import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;

// A13 제품 상세 응답. 목록은 모두 시간 순, id는 숫자 문자열(제품·작업 id는 원래 값)
public record ProductDetailResponse(ProductResponse product,
                                    List<RunItem> runs,
                                    List<AlertItem> alerts,
                                    List<InspectionItem> inspections,
                                    List<QualityEventItem> qualityEvents) {

    public record RunItem(String runId, String position, OffsetDateTime endedAt, String result, String spcStatus,
                          Double finalTorqueNm, Double finalAngleDeg, Double totalTimeSec) {

        public static RunItem from(ProductRun r) {
            return new RunItem(r.getRunId(), r.getPosition(), r.getEndedAt(), r.getResult(), r.getSpcStatus(),
                    r.getFinalTorqueNm(), r.getFinalAngleDeg(), r.getTotalTimeSec());
        }
    }

    // incidentId: 이 경보가 묶인 대응 건 (화면에서 /alerts/{incidentId}로 이동)
    public record AlertItem(String id, String incidentId, String runId, String type, List<String> metrics,
                            OffsetDateTime occurredAt) {

        public static AlertItem from(ProductAlert a) {
            List<String> metrics = a.getMetrics() == null ? List.of() : Arrays.asList(a.getMetrics().split(","));
            return new AlertItem(String.valueOf(a.getId()), String.valueOf(a.getIncidentId()), a.getRunId(),
                    a.getType(), metrics, a.getOccurredAt());
        }
    }

    public record InspectionItem(String id, String result, String note, String inspectorId, String inspectorName,
                                 OffsetDateTime inspectedAt) {

        public static InspectionItem from(Inspection i) {
            return new InspectionItem(String.valueOf(i.getId()), i.getResult(), i.getNote(),
                    String.valueOf(i.getInspectorId()), i.getInspectorName(), i.getInspectedAt());
        }
    }

    public record QualityEventItem(String id, String eventType, String fromStatus, String toStatus, String reason,
                                   String actorId, String actorName, String incidentId, String inspectionId,
                                   OffsetDateTime occurredAt) {

        public static QualityEventItem from(QualityEvent e) {
            return new QualityEventItem(String.valueOf(e.getId()), e.getEventType(), e.getFromStatus(),
                    e.getToStatus(), e.getReason(), toId(e.getActorId()), e.getActorName(),
                    toId(e.getIncidentId()), toId(e.getInspectionId()), e.getOccurredAt());
        }

        private static String toId(Long id) {
            return id == null ? null : String.valueOf(id);
        }
    }
}