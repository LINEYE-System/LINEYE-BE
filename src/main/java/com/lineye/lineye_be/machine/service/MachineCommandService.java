package com.lineye.lineye_be.machine.service;

import com.lineye.lineye_be.global.error.BusinessException;
import com.lineye.lineye_be.global.error.ErrorCode;
import com.lineye.lineye_be.machine.dto.*;
import com.lineye.lineye_be.machine.mapper.MachineCommandMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

@Service
@RequiredArgsConstructor
public class MachineCommandService {

    private final MachineCommandMapper commandMapper;
    private final ApiKeyService apiKeyService;
    private final JsonMapper jsonMapper;
    private final TestSessionService testSessionService;

    @Transactional
    public CommandResponse createCommand(
            String machineId,
            Long requestedBy,
            CommandRequest request
    ) {

        MachineControlState machine = lockMachine(machineId);

        if (machine.version() != request.version()) {
            throw new BusinessException(
                    ErrorCode.VERSION_CONFLICT
            );
        }

        validateCommandState(machine, request);

        if (commandMapper.existsPendingCommand(machineId)) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "이미 처리 중인 설비 명령이 있습니다.");
        }

        MachineCommand command = new MachineCommand();

        command.setMachineId(machineId);
        command.setRequestedBy(requestedBy);
        command.setCommand(request.command());
        command.setReason(request.reason());
        command.setRequestedVersion(request.version());

        TestSession testSession = null;
        if ("TEST".equals(request.command())) {
            testSession = testSessionService.create(machineId, requestedBy, request.targetCount());
        } else if ("START".equals(request.command())) {
            testSessionService.validateStart(machineId);
        } else if ("TEST_RUNNING".equals(machine.reportedState())) {
            testSession = testSessionService.findActiveSession(machineId);
        }

        if (testSession != null) {
            command.setIncidentId(testSession.getIncidentId());
            command.setTestSessionId(testSession.getId());
        }

        try {
            commandMapper.insertCommand(command);

        } catch (DuplicateKeyException e) {
            throw new BusinessException(
                    ErrorCode.STATE_CONFLICT,
                    "이미 처리 중인 설비 명령이 있습니다."
            );
        }

        return new CommandResponse(
                command.getId().toString(),
                "PENDING",
                "TEST".equals(request.command()) ? testSession.getId().toString() : null
        );
    }

    @Transactional
    public List<PendingCommand> getCommands(
            String authenticatedMachineId,
            String requestedMachineId
    ) {

        apiKeyService.validateMachineAccess(
                authenticatedMachineId,
                requestedMachineId
        );

        commandMapper.updateLastSeen(requestedMachineId);

        return commandMapper.findPendingCommands(
                requestedMachineId
        );
    }

    @Transactional
    public void acknowledge(
            String authenticatedMachineId,
            Long commandId,
            CommandAckRequest request
    ) {

        lockMachine(authenticatedMachineId);

        MachineCommand command = commandMapper
                .findCommandForUpdate(commandId)
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.NOT_FOUND,
                        "해당 명령을 찾을 수 없습니다."
                ));

        apiKeyService.validateMachineAccess(
                authenticatedMachineId,
                command.getMachineId()
        );

        String ackHash = apiKeyService.hash(
                jsonMapper.writeValueAsString(request)
        );

        if (!"PENDING".equals(command.getStatus())) {

            if (ackHash.equals(command.getAckHash())) {
                commandMapper.updateLastSeen(
                        authenticatedMachineId
                );
                return;
            }

            throw new BusinessException(
                    ErrorCode.STATE_CONFLICT,
                    "기존 ACK와 내용이 일치하지 않습니다."
            );
        }

        validateAck(command, request);

        int updated = commandMapper.completeCommand(
                commandId,
                request,
                ackHash
        );

        if (updated != 1) {
            throw new BusinessException(
                    ErrorCode.STATE_CONFLICT
            );
        }

        int stateUpdated = commandMapper.updateMachineState(
                authenticatedMachineId,
                request.reportedState(),
                request.reportedAt()
        );

        testSessionService.acknowledge(command, request, stateUpdated == 1);

        commandMapper.updateLastSeen(
                authenticatedMachineId
        );
    }

    private MachineControlState lockMachine(String machineId) {

        return commandMapper
                .lockMachine(machineId)
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.NOT_FOUND,
                        "등록되지 않은 설비입니다."
                ));
    }

    private void validateCommandState(
            MachineControlState machine,
            CommandRequest request
    ) {

        boolean stopped = "STOPPED".equals(machine.reportedState());
        if (("START".equals(request.command()) && !stopped)
                || ("TEST".equals(request.command()) && !stopped && !"FAULT_STOPPED".equals(machine.reportedState()))) {

            throw new BusinessException(
                    ErrorCode.STATE_CONFLICT,
                    "정지된 설비만 가동할 수 있습니다."
            );
        }

        if ("STOP".equals(request.command())
                && !"RUNNING".equals(machine.reportedState())
                && !"TEST_RUNNING".equals(machine.reportedState())) {

            throw new BusinessException(
                    ErrorCode.STATE_CONFLICT,
                    "가동 중인 설비만 중단할 수 있습니다."
            );
        }
    }

    private void validateAck(
            MachineCommand command,
            CommandAckRequest request
    ) {

        if ("FAILED".equals(request.status())) {

            if (request.reason() == null
                    || request.reason().isBlank()) {

                throw BusinessException.invalidField(
                        "reason",
                        "명령 실패 사유가 필요합니다."
                );
            }

            return;
        }

        String expectedState = switch (command.getCommand()) {
            case "START" -> "RUNNING";
            case "TEST" -> "TEST_RUNNING";
            default -> "STOPPED";
        };

        if (!expectedState.equals(request.reportedState())) {

            throw BusinessException.invalidField(
                    "reportedState",
                    "명령 실행 결과와 설비 상태가 일치하지 않습니다."
            );
        }
    }

    @Transactional(readOnly = true)
    public CommandDetailResponse getCommandDetail(
            String machineId,
            Long commandId
    ) {

        return commandMapper
                .findCommandDetail(machineId, commandId)
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.NOT_FOUND,
                        "해당 설비의 명령을 찾을 수 없습니다."
                ));
    }
}
