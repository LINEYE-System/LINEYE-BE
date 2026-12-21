package com.lineye.lineye_be.ai.controller;

import com.lineye.lineye_be.ai.dto.AnalysisDetailResponse;
import com.lineye.lineye_be.ai.dto.AnalysisListItem;
import com.lineye.lineye_be.ai.dto.AnalysisSearchCondition;
import com.lineye.lineye_be.ai.dto.CreateAnalysisRequest;
import com.lineye.lineye_be.ai.service.AnalysisService;
import com.lineye.lineye_be.global.response.ListResponse;
import com.lineye.lineye_be.global.response.PageQuery;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/analyses")
@RequiredArgsConstructor
public class AnalysisController {

    private final AnalysisService analysisService;

    // 생산 담당자만 요청. 성공 200, AI 실패 502/504 (실패도 FAILED로 기록됨)
    @PostMapping
    @PreAuthorize("hasRole('PRODUCTION')")
    public AnalysisDetailResponse create(@Valid @RequestBody CreateAnalysisRequest request,
                                         @AuthenticationPrincipal Jwt jwt) {
        return analysisService.create(request, Long.valueOf(jwt.getSubject()));
    }

    // 생산·품질 공통 조회. 설비·대응 건으로 거른다
    @GetMapping
    public ListResponse<AnalysisListItem> search(@ModelAttribute AnalysisSearchCondition cond,
                                                 @ModelAttribute PageQuery page) {
        return analysisService.search(cond, page);
    }

    // 생산·품질 공통 조회. AI 답과 AI에게 보낸 근거(context)를 함께
    @GetMapping("/{id}")
    public AnalysisDetailResponse getDetail(@PathVariable Long id) {
        return analysisService.getDetail(id);
    }
}