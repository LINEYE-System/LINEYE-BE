package com.lineye.lineye_be.alert.service;

import com.lineye.lineye_be.ai.dto.AnalysisListItem;
import com.lineye.lineye_be.ai.mapper.AnalysisMapper;
import com.lineye.lineye_be.alert.dto.*;
import com.lineye.lineye_be.alert.mapper.IncidentMapper;
import com.lineye.lineye_be.global.error.BusinessException;
import com.lineye.lineye_be.global.error.ErrorCode;
import com.lineye.lineye_be.global.response.ListResponse;
import com.lineye.lineye_be.global.response.PageQuery;
import com.lineye.lineye_be.global.response.PageResponse;
import com.lineye.lineye_be.member.dto.Role;
import com.lineye.lineye_be.report.dto.ResponseListItem;
import com.lineye.lineye_be.report.mapper.ResponseMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class IncidentService {

    private static final String RUNNING = "RUNNING";

    private final IncidentMapper incidentMapper;
    private final ResponseMapper responseMapper;
    private final AnalysisMapper analysisMapper;

    @Transactional(readOnly = true)
    public PageResponse<IncidentListItem> search(IncidentSearchCondition cond, PageQuery page) {
        List<IncidentListItem> items = incidentMapper.search(cond, page.size(), page.offset()).stream()
                .map(IncidentListItem::from)
                .toList();
        return PageResponse.of(items, page, incidentMapper.count(cond));
    }

    @Transactional(readOnly = true)
    public IncidentDetailResponse getDetail(Long id, Long memberId, Role role) {
        Incident incident = findIncident(id);

        List<IncidentDetailResponse.AlertItem> alerts = incidentMapper.findAlerts(id).stream()
                .map(IncidentDetailResponse.AlertItem::from)
                .toList();

        List<IncidentDetailResponse.RunItem> runs = incidentMapper.findRuns(id).stream()
                .map(IncidentDetailResponse.RunItem::from)
                .toList();

        List<ResponseListItem> responses = responseMapper.findByIncidentId(id).stream()
                .map(ResponseListItem::from)
                .toList();

        List<AnalysisListItem> analyses = analysisMapper.findByIncidentId(id).stream()
                .map(AnalysisListItem::from)
                .toList();

        List<IncidentDetailResponse.DecisionItem> decisions = incidentMapper.findDecisions(id).stream()
                .map(IncidentDetailResponse.DecisionItem::from)
                .toList();

        return new IncidentDetailResponse(IncidentDetailResponse.IncidentInfo.from(incident), alerts, runs,
                incidentMapper.countProducts(id), responses, analyses, decisions,
                allowedActions(incident, memberId, role));
    }

    @Transactional
    public IncidentResponse claim(Long id, Long memberId, int version) {
        Incident incident = findIncident(id);
        if (incident.getStatus() != IncidentStatus.NEW) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "이미 접수된 대응 건입니다.");
        }
        // 조회와 변경 사이에 다른 사람이 먼저 접수했을 수도 있어서, 바뀐 행 수로 한 번 더 확인
        if (incident.getVersion() != version || incidentMapper.claim(id, memberId, version) == 0) {
            throw new BusinessException(ErrorCode.VERSION_CONFLICT);
        }
        return IncidentResponse.from(findIncident(id));
    }

    // 보고 승인 → 설비 복귀 검토 또는 생산 지속 근거 → 보류 제품 처리까지 끝나야 종료할 수 있다
    @Transactional
    public IncidentResponse close(Long id, Long memberId, CloseRequest request) {
        Incident incident = findIncident(id);
        if (incident.getStatus() == IncidentStatus.CLOSED) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "이미 종료된 대응 건입니다.");
        }
        if (incident.getStatus() != IncidentStatus.REVIEWED) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "조치 보고가 승인되어야 종료할 수 있습니다.");
        }
        if (!incidentMapper.hasCloseGround(id)) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT,
                    "마지막 경보 이후의 시험 가동 통과 또는 생산 지속 판단이 있어야 종료할 수 있습니다.");
        }
        long held = incidentMapper.countHeldProducts(id);
        if (held > 0) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT,
                    "보류 중인 관련 제품 " + held + "개를 먼저 처리해야 종료할 수 있습니다.");
        }
        if (incident.getVersion() != request.version()
                || incidentMapper.close(incident, memberId, request.reason()) == 0) {
            throw new BusinessException(ErrorCode.VERSION_CONFLICT);
        }
        return IncidentResponse.from(findIncident(id));
    }

    // 이상 경보에도 생산을 계속하기로 한 판단과 근거를 남긴다. 제품 보류는 그대로 둔다
    @Transactional
    public IncidentResponse continueProduction(Long id, Long memberId, ContinueProductionRequest request) {
        Incident incident = findIncident(id);
        if (incident.getStatus() == IncidentStatus.CLOSED) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "이미 종료된 대응 건입니다.");
        }
        if (!isMachineRunning(incident)) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "설비가 가동 중일 때만 생산 지속을 판단할 수 있습니다.");
        }
        if (incident.getVersion() != request.version()
                || incidentMapper.increaseVersion(id, request.version()) == 0) {
            throw new BusinessException(ErrorCode.VERSION_CONFLICT);
        }
        incidentMapper.insertDecision(id, memberId, request.reason());
        return IncidentResponse.from(findIncident(id));
    }

    // 기간을 비우면 대응 건의 최초 경보 시각부터 종료 시각(끝나지 않았으면 지금)까지
    @Transactional(readOnly = true)
    public ListResponse<IncidentDetailResponse.RunItem> getRelatedRuns(Long id, RelatedRunCondition cond, PageQuery page) {
        Incident incident = findIncident(id);
        OffsetDateTime from = cond.from() != null ? cond.from() : incident.getFirstAt();
        OffsetDateTime to = cond.to() != null ? cond.to()
                : incident.getClosedAt() != null ? incident.getClosedAt() : OffsetDateTime.now();

        List<IncidentDetailResponse.RunItem> items = incidentMapper
                .findRelatedRuns(incident.getMachineId(), from, to, page.size(), page.offset()).stream()
                .map(IncidentDetailResponse.RunItem::from)
                .toList();
        return new ListResponse<>(items, incidentMapper.countRelatedRuns(incident.getMachineId(), from, to));
    }

    private Incident findIncident(Long id) {
        return incidentMapper.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "대응 건을 찾을 수 없습니다."));
    }

    private boolean isMachineRunning(Incident incident) {
        return RUNNING.equals(incidentMapper.findMachineState(incident.getMachineId()));
    }

    // 화면 버튼 표시용. 실제 요청이 오면 각 API 가 다시 검사
    private List<IncidentAction> allowedActions(Incident incident, Long memberId, Role role) {
        List<IncidentAction> actions = new ArrayList<>();
        if (role == Role.QUALITY) {
            if (incident.getStatus() == IncidentStatus.SUBMITTED) {
                actions.add(IncidentAction.REVIEW_RESPONSE);
            }
            if (incident.getStatus() == IncidentStatus.REVIEWED) {
                actions.add(IncidentAction.CLOSE);
            }
            if (incident.getStatus() != IncidentStatus.CLOSED) {
                actions.add(IncidentAction.LINK_PRODUCTS);
                if (isMachineRunning(incident)) {
                    actions.add(IncidentAction.CONTINUE_PRODUCTION);
                }
            }
            return actions;
        }
        if (incident.getStatus() == IncidentStatus.NEW) {
            actions.add(IncidentAction.CLAIM);
        }
        if (incident.getStatus() == IncidentStatus.IN_PROGRESS
                && memberId.equals(incident.getAssigneeId())
                && incidentMapper.countActiveResponses(incident.getId()) == 0) {
            actions.add(IncidentAction.WRITE_RESPONSE);
        }
        if (incident.getStatus() != IncidentStatus.CLOSED) {
            actions.add(IncidentAction.ANALYZE);
        }
        return actions;
    }
}
