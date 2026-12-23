package com.lineye.lineye_be.alert.service;

import com.lineye.lineye_be.alert.dto.AlertType;
import com.lineye.lineye_be.alert.mapper.IncidentMapper;
import com.lineye.lineye_be.ingest.dto.TighteningRunRequest;
import com.lineye.lineye_be.spc.dto.SpcEvaluationResult;
import com.lineye.lineye_be.spc.dto.SpcEvaluationResult.MetricEvaluation;
import com.lineye.lineye_be.spc.dto.SpcMetric;
import com.lineye.lineye_be.spc.dto.SpcStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

@Service
@RequiredArgsConstructor
public class RunAlertService {

    private final IncidentMapper incidentMapper;
    private final JsonMapper jsonMapper;

    // 체결 결과 및 SPC 평가 저장과 같은 트랜잭션에서 처리한다.
    @Transactional(propagation = Propagation.MANDATORY)
    public void createAlerts(TighteningRunRequest request, SpcEvaluationResult spcResult) {
        boolean nok = "NOK".equals(request.result());
        if (!nok && spcResult.status() == SpcStatus.NORMAL) {
            return;
        }

        incidentMapper.upsertOpenIncident(request.machineId(), request.endedAt());
        long incidentId = incidentMapper.findOpenIncidentId(request.machineId());

        if (nok) {
            insertAlert(incidentId, request, AlertType.NOK, List.of());
        }

        if (spcResult.status() == SpcStatus.ABNORMAL) {
            List<SpcMetric> metrics = spcResult.evaluations().stream()
                    .filter(evaluation -> evaluation.iSignal() == SpcStatus.ABNORMAL
                            || evaluation.mrSignal() == SpcStatus.ABNORMAL)
                    .map(MetricEvaluation::metric)
                    .toList();
            insertAlert(incidentId, request, AlertType.SPC, metrics);
        } else if (spcResult.status() == SpcStatus.NOT_EVALUATED) {
            // 최초 측정처럼 MR만 미평가인 지표는 확인 필요 경보에 포함하지 않는다.
            List<SpcMetric> metrics = spcResult.evaluations().stream()
                    .filter(evaluation -> evaluation.iSignal() == SpcStatus.NOT_EVALUATED)
                    .map(MetricEvaluation::metric)
                    .toList();
            insertAlert(incidentId, request, AlertType.NOT_EVALUATED, metrics);
        }
    }

    private void insertAlert(long incidentId, TighteningRunRequest request,
                             AlertType type, List<SpcMetric> metrics) {
        incidentMapper.insertAlert(incidentId, request.eventId(), type,
                jsonMapper.writeValueAsString(metrics), request.endedAt());
    }
}
