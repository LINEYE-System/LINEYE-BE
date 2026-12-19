package com.lineye.lineye_be.alert.service;

import com.lineye.lineye_be.alert.dto.*;
import com.lineye.lineye_be.alert.mapper.IncidentMapper;
import com.lineye.lineye_be.global.error.BusinessException;
import com.lineye.lineye_be.global.error.ErrorCode;
import com.lineye.lineye_be.global.response.PageQuery;
import com.lineye.lineye_be.global.response.PageResponse;
import com.lineye.lineye_be.member.dto.Role;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class IncidentService {

    private final IncidentMapper incidentMapper;

    @Transactional(readOnly = true)
    public PageResponse<IncidentListItem> search(IncidentSearchCondition cond, PageQuery page) {
        List<IncidentListItem> items = incidentMapper.search(cond, page.size(), page.offset()).stream()
                .map(IncidentListItem::from)
                .toList();
        return PageResponse.of(items, page, incidentMapper.count(cond));
    }

    @Transactional(readOnly = true)
    public IncidentDetailResponse getDetail(Long id, Long memberId, Role role) {
        Incident incident = incidentMapper.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "대응 건을 찾을 수 없습니다."));

        List<IncidentDetailResponse.AlertItem> alerts = incidentMapper.findAlerts(id).stream()
                .map(IncidentDetailResponse.AlertItem::from)
                .toList();

        List<IncidentDetailResponse.RunItem> runs = incidentMapper.findRuns(id).stream()
                .map(IncidentDetailResponse.RunItem::from)
                .toList();

        return new IncidentDetailResponse(IncidentDetailResponse.IncidentInfo.from(incident), alerts, runs,
                incidentMapper.countProducts(id), List.of(), List.of(),
                allowedActions(incident, memberId, role));
    }

    // 화면 버튼 표시용. 실제 요청이 오면 각 API 가 다시 검사
    private List<IncidentAction> allowedActions(Incident incident, Long memberId, Role role) {
        if (role != Role.PRODUCTION) {
            return List.of();
        }
        List<IncidentAction> actions = new ArrayList<>();
        if (incident.getStatus() == IncidentStatus.NEW) {
            actions.add(IncidentAction.CLAIM);
        }
        if (incident.getStatus() == IncidentStatus.IN_PROGRESS
                && memberId.equals(incident.getAssigneeId())
                && incidentMapper.countActiveResponses(incident.getId()) == 0) {
            actions.add(IncidentAction.WRITE_RESPONSE);
        }
        return actions;
    }

}
