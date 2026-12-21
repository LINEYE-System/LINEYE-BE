package com.lineye.lineye_be.report.service;

import com.lineye.lineye_be.alert.dto.Incident;
import com.lineye.lineye_be.alert.dto.IncidentStatus;
import com.lineye.lineye_be.alert.mapper.IncidentMapper;
import com.lineye.lineye_be.global.error.BusinessException;
import com.lineye.lineye_be.global.error.ErrorCode;
import com.lineye.lineye_be.global.response.ListResponse;
import com.lineye.lineye_be.global.response.PageQuery;
import com.lineye.lineye_be.report.dto.*;
import com.lineye.lineye_be.report.mapper.ResponseMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ResponseService {

    private static final String ALREADY_WRITTEN = "이미 작성한 조치 기록이 있습니다.";

    private final ResponseMapper responseMapper;
    private final IncidentMapper incidentMapper;

    @Transactional
    public ResponseRecordResponse create(Long memberId, CreateResponseRequest request) {
        Incident incident = incidentMapper.findById(request.alertId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "대응 건을 찾을 수 없습니다."));
        if (!memberId.equals(incident.getAssigneeId())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "대응 건 담당자만 작성할 수 있습니다.");
        }
        if (incident.getStatus() != IncidentStatus.IN_PROGRESS) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "처리 중인 대응 건에만 작성할 수 있습니다.");
        }
        if (incidentMapper.countActiveResponses(incident.getId()) > 0) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, ALREADY_WRITTEN);
        }
        if (request.analysisId() != null && responseMapper.countAnalysis(request.analysisId(), incident.getId()) == 0) {
            throw BusinessException.invalidField("analysisId", "같은 대응 건의 AI 분석만 연결할 수 있습니다.");
        }

        ResponseRecord record = new ResponseRecord();
        record.setIncidentId(incident.getId());
        record.setAuthorId(memberId);
        record.setAnalysisId(request.analysisId());
        record.setTitle(request.title());
        record.setInspectionNote(request.inspectionNote());
        record.setCause(request.cause());
        record.setActionNote(request.actionNote());
        try {
            responseMapper.insert(record);
        } catch (DuplicateKeyException e) {
            // 위 검사를 동시에 통과한 다른 요청이 먼저 저장한 경우 (DB의 uq_response_active가 막음)
            throw new BusinessException(ErrorCode.STATE_CONFLICT, ALREADY_WRITTEN);
        }

        return ResponseRecordResponse.from(findResponse(record.getId()));
    }

    @Transactional(readOnly = true)
    public ResponseRecordResponse getDetail(Long id) {
        return ResponseRecordResponse.from(findResponse(id));
    }

    @Transactional(readOnly = true)
    public ListResponse<ResponseListItem> search(ResponseSearchCondition cond, PageQuery page) {
        List<ResponseListItem> items = responseMapper.search(cond, page.size(), page.offset()).stream()
                .map(ResponseListItem::from)
                .toList();
        return new ListResponse<>(items, responseMapper.count(cond));
    }

    private ResponseRecord findResponse(Long id) {
        return responseMapper.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "조치 기록을 찾을 수 없습니다."));
    }
}