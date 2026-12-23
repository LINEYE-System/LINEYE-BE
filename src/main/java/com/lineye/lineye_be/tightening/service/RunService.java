package com.lineye.lineye_be.tightening.service;

import com.lineye.lineye_be.global.error.BusinessException;
import com.lineye.lineye_be.global.error.ErrorCode;
import com.lineye.lineye_be.global.response.PageQuery;
import com.lineye.lineye_be.tightening.dto.RunDetailResponse;
import com.lineye.lineye_be.tightening.dto.RunListResponse;
import com.lineye.lineye_be.tightening.dto.RunResponse;
import com.lineye.lineye_be.tightening.dto.RunSearchCondition;
import com.lineye.lineye_be.tightening.mapper.RunMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class RunService {

    private final RunMapper runMapper;

    @Transactional(readOnly = true)
    public RunListResponse search(RunSearchCondition cond, PageQuery page) {
        if (cond.from() != null && cond.to() != null && !cond.from().isBefore(cond.to())) {
            throw BusinessException.invalidField("from", "시작 시각은 끝 시각보다 앞이어야 합니다.");
        }

        long offset = (long) page.page() * page.size();
        return new RunListResponse(
                runMapper.search(cond, page.size(), offset),
                page.page(),
                page.size(),
                runMapper.count(cond)
        );
    }

    @Transactional(readOnly = true)
    public RunDetailResponse getDetail(String runId) {

        RunResponse run = runMapper.findById(runId)
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.NOT_FOUND,
                        "해당 체결 결과를 찾을 수 없습니다."
                ));

        return new RunDetailResponse(
                run,
                runMapper.findSteps(runId),
                runMapper.findEvaluations(runId),
                runMapper.findAlerts(runId).stream()
                        .map(RunDetailResponse.AlertItem::from)
                        .toList()
        );
    }
}
