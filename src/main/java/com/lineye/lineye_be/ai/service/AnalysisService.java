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

    private final AnalysisMapper analysisMapper;
    private final JsonMapper jsonMapper;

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

    // DB의 JSON 글자를 응답 모양으로 바꾼다. 답이 없으면(실패·요청 중) 빈 목록
    AnalysisDetailResponse toDetail(Analysis analysis) {
        AnalysisResult result = analysis.getResponse() == null
                ? AnalysisResult.EMPTY
                : jsonMapper.readValue(analysis.getResponse(), AnalysisResult.class);
        JsonNode context = jsonMapper.readTree(analysis.getContextSnapshot());
        return AnalysisDetailResponse.of(analysis, result, context);
    }
}