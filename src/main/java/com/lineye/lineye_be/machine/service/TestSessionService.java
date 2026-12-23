package com.lineye.lineye_be.machine.service;

import com.lineye.lineye_be.alert.dto.Incident;
import com.lineye.lineye_be.alert.dto.IncidentStatus;
import com.lineye.lineye_be.global.error.BusinessException;
import com.lineye.lineye_be.global.error.ErrorCode;
import com.lineye.lineye_be.machine.dto.CommandAckRequest;
import com.lineye.lineye_be.machine.dto.MachineCommand;
import com.lineye.lineye_be.machine.dto.MachineControlState;
import com.lineye.lineye_be.machine.dto.TestRunSummary;
import com.lineye.lineye_be.machine.dto.TestSession;
import com.lineye.lineye_be.machine.mapper.MachineCommandMapper;
import com.lineye.lineye_be.machine.mapper.TestSessionMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.time.OffsetDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class TestSessionService {

    private static final int DEFAULT_TARGET_COUNT = 10;

    private final TestSessionMapper testSessionMapper;
    private final MachineCommandMapper commandMapper;
    private final JsonMapper jsonMapper;

    // 호출자는 설비 행을 잠근 상태에서 세션과 제어 명령을 함께 처리한다.
    public TestSession create(String machineId, Long requestedBy, Integer requestedCount) {
        int targetCount = requestedCount == null ? DEFAULT_TARGET_COUNT : requestedCount;
        if (targetCount <= 0 || targetCount % 2 != 0) {
            throw BusinessException.invalidField("targetCount", "시험 체결 수량은 양의 짝수여야 합니다.");
        }

        Incident incident = testSessionMapper.findOpenIncident(machineId)
                .orElseThrow(() -> new BusinessException(ErrorCode.STATE_CONFLICT, "시험 가동할 이상 대응 건이 없습니다."));
        if (incident.getStatus() != IncidentStatus.REVIEWED) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "조치 보고가 승인된 후 시험 가동할 수 있습니다.");
        }
        verifyNoActiveSession(machineId);

        TestSession session = new TestSession();
        session.setMachineId(machineId);
        session.setIncidentId(incident.getId());
        session.setRequestedBy(requestedBy);
        session.setTargetCount(targetCount);
        testSessionMapper.insertSession(session);
        return session;
    }

    public TestSession findActiveSession(String machineId) {
        return testSessionMapper.findActiveSession(machineId).orElse(null);
    }

    public void validateStart(String machineId) {
        verifyNoActiveSession(machineId);

        Incident incident = testSessionMapper.findOpenIncident(machineId).orElse(null);
        if (incident == null) {
            return;
        }

        TestSession latest = testSessionMapper.findLatestSession(incident.getId()).orElse(null);
        if (!isResumeEvidence(incident, latest)) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "마지막 경보 이후의 시험 가동 통과가 필요합니다.");
        }
    }

    // START 검증과 조회 응답이 같은 시험 통과 조건을 사용한다.
    static boolean isResumeEvidence(Incident incident, TestSession latest) {
        return incident != null && incident.getStatus() == IncidentStatus.REVIEWED
                && latest != null && "PASSED".equals(latest.getStatus())
                && latest.isStopConfirmed() && latest.getEndedAt() != null
                && latest.getEndedAt().isAfter(incident.getLastAt());
    }

    private void verifyNoActiveSession(String machineId) {
        if (findActiveSession(machineId) != null) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "진행 중인 시험 가동이 있습니다.");
        }
    }

    public TestSession validateRun(String machineId, Long sessionId) {
        TestSession session = testSessionMapper.findById(sessionId, machineId)
                .orElseThrow(() -> BusinessException.invalidField("testSessionId", "해당 설비의 시험 세션을 찾을 수 없습니다."));

        if ("PASSED".equals(session.getStatus())
                || testSessionMapper.summarize(sessionId).completedCount() >= session.getTargetCount()) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "이미 목표 체결 수량을 완료한 시험 가동입니다.");
        }
        // ACK나 중단 직전 결과의 전송이 지연된 경우에도 목표 수량 내의 데이터를 보존한다.
        return session;
    }

    public void recordRun(TestSession session) {
        if ("RUNNING".equals(session.getStatus())) {
            queueStopIfComplete(session);
        }
    }

    public void acknowledge(MachineCommand command, CommandAckRequest ack, boolean stateUpdated) {
        if (command.getTestSessionId() == null) {
            return;
        }
        TestSession session = testSessionMapper.findById(command.getTestSessionId(), command.getMachineId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "시험 세션을 찾을 수 없습니다."));

        if ("TEST".equals(command.getCommand()) && "PENDING".equals(session.getStatus())) {
            if ("APPLIED".equals(ack.status()) && stateUpdated) {
                testSessionMapper.startSession(session.getId(), ack.reportedAt());
                session.setStatus("RUNNING");
                queueStopIfComplete(session);
            } else {
                finish(session, "FAILED", ack.reportedAt(), false, testSessionMapper.summarize(session.getId()));
            }
        } else if ("STOP".equals(command.getCommand()) && "RUNNING".equals(session.getStatus())) {
            acknowledgeStop(session, ack, stateUpdated);
        }
    }

    private void queueStopIfComplete(TestSession session) {
        if (testSessionMapper.summarize(session.getId()).completedCount() < session.getTargetCount()
                || commandMapper.existsPendingCommand(session.getMachineId())) {
            return;
        }

        MachineControlState machine = commandMapper.lockMachine(session.getMachineId()).orElseThrow();
        if (!"TEST_RUNNING".equals(machine.reportedState())) {
            return;
        }

        // 기존 STOP 명령으로 실제 정지를 확인한다. 목표 수량 도달만으로 통과시키지 않는다.
        MachineCommand stop = new MachineCommand();
        stop.setMachineId(session.getMachineId());
        stop.setIncidentId(session.getIncidentId());
        stop.setTestSessionId(session.getId());
        stop.setRequestedBy(session.getRequestedBy());
        stop.setCommand("STOP");
        stop.setReason("시험 가동 목표 수량 완료 후 정지 확인");
        stop.setRequestedVersion(machine.version());
        commandMapper.insertCommand(stop);
    }

    private void acknowledgeStop(TestSession session, CommandAckRequest ack, boolean stateUpdated) {
        TestRunSummary summary = testSessionMapper.summarize(session.getId());
        // 설비가 목표 수량에서 스스로 정지했다면 STOP이 FAILED여도 STOPPED 보고로 정지를 확인할 수 있다.
        boolean stopConfirmed = stateUpdated && "STOPPED".equals(ack.reportedState())
                && (summary.lastEndedAt() == null || !ack.reportedAt().isBefore(summary.lastEndedAt()));
        if (stopConfirmed) {
            String status = summary.completedCount() < session.getTargetCount() ? "CANCELLED"
                    : summary.isPassed(session.getTargetCount()) ? "PASSED" : "FAILED";
            finish(session, status, ack.reportedAt(), true, summary);
        } else if (summary.completedCount() >= session.getTargetCount()
                || !"TEST_RUNNING".equals(ack.reportedState()) || !stateUpdated) {
            finish(session, "FAILED", ack.reportedAt(), false, summary);
        }
    }

    private void finish(TestSession session, String status, OffsetDateTime endedAt, boolean stopConfirmed,
                        TestRunSummary summary) {
        int target = session.getTargetCount();
        List<TestCheck> checks = List.of(
                new TestCheck("목표 체결 수량", summary.completedCount() == target, summary.completedCount() + "/" + target),
                new TestCheck("체결 결과 OK", summary.okCount() == target, summary.okCount() + "/" + target),
                new TestCheck("SPC 정상", summary.completedCount() == target && summary.spcAbnormalCount() == 0
                        && summary.unevaluatedCount() == 0, "SPC 이상 " + summary.spcAbnormalCount() + "건"),
                new TestCheck("미평가 없음", summary.completedCount() == target && summary.unevaluatedCount() == 0,
                        "미평가 " + summary.unevaluatedCount() + "건"),
                new TestCheck("설비 정지 확인", stopConfirmed, stopConfirmed ? "STOPPED" : "정지 미확인")
        );
        testSessionMapper.finishSession(session.getId(), status, endedAt, stopConfirmed, jsonMapper.writeValueAsString(checks));
    }

    private record TestCheck(String name, boolean passed, String detail) {
    }
}
