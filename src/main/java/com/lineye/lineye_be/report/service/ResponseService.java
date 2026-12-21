package com.lineye.lineye_be.report.service;

import com.lineye.lineye_be.alert.dto.Incident;
import com.lineye.lineye_be.alert.dto.IncidentDetailResponse;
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
        validateAnalysis(request.analysisId(), incident.getId());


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

    @Transactional
    public ResponseRecordResponse update(Long id, Long memberId, UpdateResponseRequest request) {
        ResponseRecord record = findResponse(id);
        if (!memberId.equals(record.getAuthorId())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "본인이 작성한 조치 기록만 수정할 수 있습니다.");
        }
        if (record.getStatus() != ResponseStatus.DRAFT && record.getStatus() != ResponseStatus.REJECTED) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "제출되었거나 승인된 조치 기록은 수정할 수 없습니다.");
        }
        if (record.getVersion() != request.version()) {
            throw new BusinessException(ErrorCode.VERSION_CONFLICT);
        }
        validateAnalysis(request.analysisId(), record.getIncidentId());

        record.setTitle(request.title());
        record.setInspectionNote(request.inspectionNote());
        record.setCause(request.cause());
        record.setActionNote(request.actionNote());
        record.setAnalysisId(request.analysisId());
        // 조회와 변경 사이에 다른 요청이 먼저 바꿨을 수도 있어서, 바뀐 행 수로 한 번 더 확인
        if (responseMapper.update(record) == 0) {
            throw new BusinessException(ErrorCode.VERSION_CONFLICT);
        }
        return ResponseRecordResponse.from(findResponse(id));
    }

    @Transactional
    public void delete(Long id, Long memberId, int version) {
        ResponseRecord record = findResponse(id);
        if (!memberId.equals(record.getAuthorId())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "본인이 작성한 조치 기록만 삭제할 수 있습니다.");
        }
        if (record.getStatus() != ResponseStatus.DRAFT) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "제출하지 않은 초안만 삭제할 수 있습니다.");
        }
        if (record.getVersion() != version || responseMapper.softDelete(id, version) == 0) {
            throw new BusinessException(ErrorCode.VERSION_CONFLICT);
        }
    }

    // 조치 기록 제출 + 제출본 사본 저장 + 대응 건 SUBMITTED. 셋 중 하나라도 실패하면 모두 되돌린다
    @Transactional
    public ResponseRecordResponse submit(Long id, Long memberId, int version) {
        ResponseRecord record = findResponse(id);
        if (!memberId.equals(record.getAuthorId())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "본인이 작성한 조치 기록만 제출할 수 있습니다.");
        }
        if (record.getStatus() != ResponseStatus.DRAFT && record.getStatus() != ResponseStatus.REJECTED) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "이미 제출되었거나 승인된 조치 기록입니다.");
        }
        if (record.getVersion() != version || responseMapper.submit(id, version) == 0) {
            throw new BusinessException(ErrorCode.VERSION_CONFLICT);
        }
        // 첫 제출은 처리 중(IN_PROGRESS), 재제출은 반려됨(REJECTED) 대응 건이어야 한다
        if (incidentMapper.markSubmitted(record.getIncidentId()) == 0) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "대응 건이 제출할 수 있는 상태가 아닙니다.");
        }
        responseMapper.insertSubmission(id);
        return ResponseRecordResponse.from(findResponse(id));
    }

    // 조치 기록 승인·반려 + 제출본에 검토 결과 + 대응 건 REVIEWED·REJECTED. 하나라도 실패하면 모두 되돌린다
    @Transactional
    public ReviewResultResponse review(Long id, Long reviewerId, ReviewResponseRequest request) {
        boolean approve = request.decision() == ReviewDecision.APPROVE;
        if (!approve && (request.comment() == null || request.comment().isBlank())) {
            throw BusinessException.invalidField("comment", "반려 사유를 입력해 주세요.");
        }
        ResponseRecord record = findResponse(id);
        if (record.getStatus() != ResponseStatus.SUBMITTED) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "제출된 조치 기록만 검토할 수 있습니다.");
        }
        ResponseStatus next = approve ? ResponseStatus.APPROVED : ResponseStatus.REJECTED;
        if (record.getVersion() != request.version() || responseMapper.review(id, request.version(), next) == 0) {
            throw new BusinessException(ErrorCode.VERSION_CONFLICT);
        }
        if (responseMapper.reviewSubmission(id, reviewerId, request.decision(), request.comment()) == 0) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "검토할 제출본이 없습니다.");
        }
        IncidentStatus incidentNext = approve ? IncidentStatus.REVIEWED : IncidentStatus.REJECTED;
        if (incidentMapper.markReviewed(record.getIncidentId(), incidentNext) == 0) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "대응 건이 검토할 수 있는 상태가 아닙니다.");
        }
        Incident incident = incidentMapper.findById(record.getIncidentId()).orElseThrow();
        return new ReviewResultResponse(ResponseRecordResponse.from(findResponse(id)),
                IncidentDetailResponse.IncidentInfo.from(incident));
    }

    @Transactional(readOnly = true)
    public ResponseDetailResponse getDetail(Long id) {
        ResponseRecordResponse record = ResponseRecordResponse.from(findResponse(id));
        List<ReviewHistoryItem> reviews = responseMapper.findSubmissions(id).stream()
                .map(ReviewHistoryItem::from)
                .toList();
        return new ResponseDetailResponse(record, reviews);
    }

    @Transactional(readOnly = true)
    public ListResponse<ResponseListItem> search(ResponseSearchCondition cond, PageQuery page) {
        List<ResponseListItem> items = responseMapper.search(cond, page.size(), page.offset()).stream()
                .map(ResponseListItem::from)
                .toList();
        return new ListResponse<>(items, responseMapper.count(cond));
    }

    // 연결하려는 AI 분석은 같은 대응 건의 것이어야 한다 (없으면 검사하지 않음)
    private void validateAnalysis(Long analysisId, Long incidentId) {
        if (analysisId != null && responseMapper.countAnalysis(analysisId, incidentId) == 0) {
            throw BusinessException.invalidField("analysisId", "같은 대응 건의 AI 분석만 연결할 수 있습니다.");
        }
    }

    private ResponseRecord findResponse(Long id) {
        return responseMapper.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "조치 기록을 찾을 수 없습니다."));
    }
}