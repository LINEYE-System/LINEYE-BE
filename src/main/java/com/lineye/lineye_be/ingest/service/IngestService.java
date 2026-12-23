package com.lineye.lineye_be.ingest.service;

import com.lineye.lineye_be.alert.service.RunAlertService;
import com.lineye.lineye_be.global.error.BusinessException;
import com.lineye.lineye_be.global.error.ErrorCode;
import com.lineye.lineye_be.ingest.dto.*;
import com.lineye.lineye_be.ingest.mapper.IngestMapper;
import com.lineye.lineye_be.machine.service.ApiKeyService;
import com.lineye.lineye_be.product.service.ProductQualityService;
import com.lineye.lineye_be.spc.dto.SpcEvaluationResult;
import com.lineye.lineye_be.spc.service.SpcService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class IngestService {

    private final IngestMapper ingestMapper;
    private final ApiKeyService apiKeyService;
    private final JsonMapper jsonMapper;
    private final SpcService spcService;
    private final RunAlertService runAlertService;
    private final ProductQualityService productQualityService;

    @Transactional
    public boolean ingest(
            String authenticatedMachineId,
            TighteningRunRequest request
    ) {

        apiKeyService.validateMachineAccess(
                authenticatedMachineId,
                request.machineId()
        );

        validateRequest(request);

        String programKey = ingestMapper
                .lockMachine(request.machineId())
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.NOT_FOUND,
                        "등록되지 않은 설비입니다."
                ));

        String payloadHash = apiKeyService.hash(
                jsonMapper.writeValueAsString(request)
        );

        ExistingRun existingRun = ingestMapper
                .findRunByEventId(request.eventId())
                .orElse(null);

        if (existingRun != null) {

            if (!existingRun.machineId().equals(request.machineId())
                    || !existingRun.payloadHash().equals(payloadHash)) {

                throw new BusinessException(
                        ErrorCode.STATE_CONFLICT,
                        "기존 체결 데이터와 내용이 일치하지 않습니다."
                );
            }

            ingestMapper.updateLastSeen(request.machineId());

            return false;
        }

        validateTestSession(request);

        try {

            SpcEvaluationResult spcResult =
                    spcService.evaluate(request, programKey);

            saveProduct(request);

            ingestMapper.insertRun(
                    request,
                    programKey,
                    payloadHash,
                    spcResult.status()
            );

            for (StepRequest step : request.steps()) {

                ingestMapper.insertStep(
                        request.eventId(),
                        step
                );
            }

            spcService.saveEvaluations(
                    request.eventId(),
                    spcResult
            );

            runAlertService.createAlerts(request, spcResult);
            productQualityService.evaluate(request);

            ingestMapper.updateLastSeen(request.machineId());

        } catch (DuplicateKeyException e) {

            throw new BusinessException(
                    ErrorCode.STATE_CONFLICT,
                    "체결 데이터의 고유 식별자가 충돌합니다."
            );
        }

        return true;
    }

    private void saveProduct(TighteningRunRequest request) {

        ProductIdentity product = ingestMapper
                .findProduct(request.productId())
                .orElse(null);

        if (product == null) {
            ingestMapper.insertProduct(request);
            return;
        }

        if (!product.machineId().equals(request.machineId())
                || !product.mode().equals(request.mode())
                || !Objects.equals(
                product.testSessionId(),
                request.testSessionId()
        )) {

            throw new BusinessException(
                    ErrorCode.STATE_CONFLICT,
                    "기존 제품의 설비 또는 생산 정보가 일치하지 않습니다."
            );
        }
    }

    private void validateRequest(TighteningRunRequest request) {

        if (request.endedAt().isBefore(request.startedAt())) {
            throw BusinessException.invalidField(
                    "endedAt",
                    "종료 시각은 시작 시각보다 빠를 수 없습니다."
            );
        }

        boolean testMode = "TEST".equals(request.mode());

        if (testMode != (request.testSessionId() != null)) {
            throw BusinessException.invalidField(
                    "testSessionId",
                    "시험 생산 모드와 시험 세션 ID가 일치하지 않습니다."
            );
        }

        Set<Integer> stepNumbers = new HashSet<>();

        for (StepRequest step : request.steps()) {
            if (!stepNumbers.add(step.stepNo())) {
                throw BusinessException.invalidField(
                        "steps",
                        "체결 단계 번호는 중복될 수 없습니다."
                );
            }
        }
    }

    private void validateTestSession(
            TighteningRunRequest request
    ) {
        if ("TEST".equals(request.mode())
                && !ingestMapper.existsTestSession(
                request.testSessionId(),
                request.machineId()
        )) {

            throw BusinessException.invalidField(
                    "testSessionId",
                    "해당 설비의 시험 세션을 찾을 수 없습니다."
            );
        }
    }
}
