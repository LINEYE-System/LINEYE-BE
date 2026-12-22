package com.lineye.lineye_be.alert.controller;

import com.lineye.lineye_be.alert.dto.*;
import com.lineye.lineye_be.alert.service.IncidentService;
import com.lineye.lineye_be.global.response.ListResponse;
import com.lineye.lineye_be.global.response.PageQuery;
import com.lineye.lineye_be.global.response.PageResponse;
import com.lineye.lineye_be.member.dto.Role;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

// /alerts의 id는 대응 건(incident) id다
@RestController
@RequestMapping("/api/v1/alerts")
@RequiredArgsConstructor
public class AlertController {

    private final IncidentService incidentService;

    @GetMapping
    public PageResponse<IncidentListItem> search(@ModelAttribute IncidentSearchCondition cond,
                                                 @ModelAttribute PageQuery page) {
        return incidentService.search(cond, page);
    }

    @GetMapping("/{id}")
    public IncidentDetailResponse getDetail(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        return incidentService.getDetail(id, Long.valueOf(jwt.getSubject()), Role.valueOf(jwt.getClaimAsString("role")));
    }

    // 생산 담당자만. 품질 담당자가 부르면 403
    @PostMapping("/{id}/claim")
    @PreAuthorize("hasRole('PRODUCTION')")
    public IncidentResponse claim(@PathVariable Long id, @Valid @RequestBody ClaimRequest request,
                                  @AuthenticationPrincipal Jwt jwt) {
        return incidentService.claim(id, Long.valueOf(jwt.getSubject()), request.version());
    }

    // 품질 담당자만. 설비가 실제 가동 중일 때만 기록할 수 있다
    @PostMapping("/{id}/continue-production")
    @PreAuthorize("hasRole('QUALITY')")
    public IncidentResponse continueProduction(@PathVariable Long id,
                                               @Valid @RequestBody ContinueProductionRequest request,
                                               @AuthenticationPrincipal Jwt jwt) {
        return incidentService.continueProduction(id, Long.valueOf(jwt.getSubject()), request);
    }

    // 품질 담당자만. 종료 조건이 하나라도 남으면 409
    @PostMapping("/{id}/close")
    @PreAuthorize("hasRole('QUALITY')")
    public IncidentResponse close(@PathVariable Long id, @Valid @RequestBody CloseRequest request,
                                  @AuthenticationPrincipal Jwt jwt) {
        return incidentService.close(id, Long.valueOf(jwt.getSubject()), request);
    }

    // 영향 가능성이 있는 작업 후보(불량 확정이 아님). 생산·품질 모두 조회
    @GetMapping("/{id}/related-runs")
    public ListResponse<IncidentDetailResponse.RunItem> getRelatedRuns(@PathVariable Long id,
                                                                       @ModelAttribute RelatedRunCondition cond,
                                                                       @ModelAttribute PageQuery page) {
        return incidentService.getRelatedRuns(id, cond, page);
    }
}
