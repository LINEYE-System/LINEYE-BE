package com.lineye.lineye_be.ai.service;

import com.lineye.lineye_be.ai.dto.*;
import com.lineye.lineye_be.ai.mapper.AnalysisMapper;
import com.lineye.lineye_be.global.error.BusinessException;
import com.lineye.lineye_be.global.error.ErrorCode;
import com.lineye.lineye_be.global.response.ListResponse;
import com.lineye.lineye_be.global.response.PageQuery;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

@Service
@RequiredArgsConstructor
public class AnalysisService {

    private static final int DEFAULT_LIMIT = 50;

    private final AnalysisMapper analysisMapper;
    private final AnalysisContextCollector contextCollector;
    private final AnalysisAiClient aiClient;
    private final JsonMapper jsonMapper;

    // 트랜잭션을 걸지 않는다: PENDING 저장은 바로 커밋되고, AI를 기다리는 30초 동안 DB 연결·잠금을 잡지 않는다
    public AnalysisDetailResponse create(CreateAnalysisRequest request, Long requesterId) {
        validateTarget(request);
        int limit = request.limit() == null ? DEFAULT_LIMIT : request.limit();
        AnalysisContext context = contextCollector.collect(request.machineId(), request.position(), limit,
                request.alertId());

        Analysis analysis = new Analysis();
        analysis.setMachineId(request.machineId());
        analysis.setIncidentId(request.alertId());
        analysis.setRequesterId(requesterId);
        analysis.setPosition(request.position());
        analysis.setSampleLimit(limit);
        analysis.setQuestion(request.question());
        analysis.setContextSnapshot(jsonMapper.writeValueAsString(context));
        analysis.setStatus(AnalysisStatus.PENDING);
        analysisMapper.insert(analysis);

        try {
            AiAnswer answer = aiClient.ask(request.question(), analysis.getContextSnapshot());
            AnalysisResult result = new AnalysisResult(answer.summary(), answer.candidates(), answer.checks(),
                    contextCollector.evidence(context), answer.limitations());
            analysisMapper.complete(analysis.getId(), AnalysisStatus.SUCCESS,
                    jsonMapper.writeValueAsString(result), null);
        } catch (BusinessException e) {
            // 실패도 기록으로 남긴다 (화면 목록에 FAILED로 보이고, 사용자는 수동 조치로 진행)
            analysisMapper.complete(analysis.getId(), AnalysisStatus.FAILED, null, e.getErrorCode().name());
            throw e;
        }
        return toDetail(analysisMapper.findById(analysis.getId()).orElseThrow());
    }

    @Transactional(readOnly = true)
    public ListResponse<AnalysisListItem> search(AnalysisSearchCondition cond, PageQuery page) {
        List<AnalysisListItem> items = analysisMapper.search(cond, page.size(), page.offset()).stream()
                .map(AnalysisListItem::from)
                .toList();
        return new ListResponse<>(items, analysisMapper.count(cond));
    }

    @Transactional(readOnly = true)
    public AnalysisDetailResponse getDetail(Long id) {
        Analysis analysis = analysisMapper.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "AI 분석을 찾을 수 없습니다."));
        return toDetail(analysis);
    }

    // 없는 설비 400 → 없는 대응 건 404 → 다른 설비의 대응 건 400 → 종료된 대응 건 409
    private void validateTarget(CreateAnalysisRequest request) {
        if (!analysisMapper.existsMachine(request.machineId())) {
            throw BusinessException.invalidField("machineId", "등록되지 않은 설비입니다.");
        }
        if (request.alertId() == null) {
            return;
        }
        IncidentState incident = analysisMapper.findIncidentState(request.alertId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "대응 건을 찾을 수 없습니다."));
        if (!incident.machineId().equals(request.machineId())) {
            throw BusinessException.invalidField("alertId", "같은 설비의 대응 건이 아닙니다.");
        }
        if ("CLOSED".equals(incident.status())) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "종료된 대응 건에는 분석을 요청할 수 없습니다.");
        }
    }

    // DB의 JSON 글자를 응답 모양으로 바꾼다. 답이 없으면(실패·요청 중) 빈 목록
    AnalysisDetailResponse toDetail(Analysis analysis) {
        AnalysisResult result = analysis.getResponse() == null
                ? AnalysisResult.EMPTY
                : jsonMapper.readValue(analysis.getResponse(), AnalysisResult.class);
        JsonNode context = jsonMapper.readTree(analysis.getContextSnapshot());
        return AnalysisDetailResponse.of(analysis, result, context);
    }
}