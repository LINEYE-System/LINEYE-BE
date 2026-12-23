package com.lineye.lineye_be.machine.service;

import com.lineye.lineye_be.alert.dto.Incident;
import com.lineye.lineye_be.global.error.BusinessException;
import com.lineye.lineye_be.global.error.ErrorCode;
import com.lineye.lineye_be.global.response.PageQuery;
import com.lineye.lineye_be.machine.dto.*;
import com.lineye.lineye_be.machine.mapper.MachineCommandMapper;
import com.lineye.lineye_be.machine.mapper.MachineMapper;
import com.lineye.lineye_be.machine.mapper.TestSessionMapper;
import com.lineye.lineye_be.machine.mapper.TestSessionQueryMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TestSessionQueryService {
    private final TestSessionQueryMapper queryMapper;
    private final TestSessionMapper sessionMapper;
    private final MachineMapper machineMapper;
    private final MachineCommandMapper commandMapper;
    private final JsonMapper jsonMapper;

    public TestSessionListResponse search(String machineId, TestSessionSearchCondition cond, PageQuery page) {
        MachineDetailResponse machine = findMachine(machineId);
        Long eligibleId = eligibleSessionId(machine);
        long offset = (long) page.page() * page.size();
        List<TestSessionListItem> items = queryMapper.search(machineId, cond, page.size(), offset).stream()
                .map(row -> row.toListItem(Objects.equals(row.id(), eligibleId)))
                .toList();
        return new TestSessionListResponse(items, page.page(), page.size(), queryMapper.count(machineId, cond));
    }

    public TestSessionDetailResponse getDetail(String machineId, Long sessionId) {
        MachineDetailResponse machine = findMachine(machineId);
        TestSessionQueryRow row = queryMapper.findDetail(machineId, sessionId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "해당 설비의 시험 가동을 찾을 수 없습니다."));
        OffsetDateTime cutoff = row.startedAt() != null ? row.startedAt() : row.createdAt();
        TestMeasurementAverages before = queryMapper.findBeforeAverages(machineId, cutoff, row.targetCount());
        TestMeasurementAverages after = queryMapper.findAfterAverages(machineId, sessionId);
        return new TestSessionDetailResponse(
                new TestSessionDetailResponse.SessionInfo(row.id().toString(), row.incidentId().toString(),
                        row.startedAt(), row.endedAt()),
                row.status(), row.targetCount(), row.completedCount(), row.okCount(), row.spcAbnormalCount(),
                row.unevaluatedCount(), parseChecks(row.checksJson()),
                TestSessionDetailResponse.BeforeAfter.from(
                        before == null ? TestMeasurementAverages.empty() : before,
                        after == null ? TestMeasurementAverages.empty() : after),
                Objects.equals(row.id(), eligibleSessionId(machine)));
    }

    private MachineDetailResponse findMachine(String machineId) {
        return machineMapper.findDetailById(machineId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "등록되지 않은 설비입니다."));
    }

    private Long eligibleSessionId(MachineDetailResponse machine) {
        if (!"STOPPED".equals(machine.reportedState()) || commandMapper.existsPendingCommand(machine.id())
                || sessionMapper.findActiveSession(machine.id()).isPresent()) {
            return null;
        }
        Incident incident = queryMapper.findOpenIncident(machine.id()).orElse(null);
        if (incident == null) {
            return null;
        }
        TestSession latest = sessionMapper.findLatestSession(incident.getId()).orElse(null);
        return TestSessionService.isResumeEvidence(incident, latest) ? latest.getId() : null;
    }

    private List<TestSessionDetailResponse.Check> parseChecks(String checks) {
        if (checks == null) {
            return List.of();
        }
        TestSessionDetailResponse.Check[] parsed = jsonMapper.readValue(checks, TestSessionDetailResponse.Check[].class);
        return parsed == null ? List.of() : List.of(parsed);
    }
}
