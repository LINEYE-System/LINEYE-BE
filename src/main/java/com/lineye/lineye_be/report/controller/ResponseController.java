package com.lineye.lineye_be.report.controller;

import com.lineye.lineye_be.global.response.ListResponse;
import com.lineye.lineye_be.global.response.PageQuery;
import com.lineye.lineye_be.report.dto.*;
import com.lineye.lineye_be.report.service.ResponseService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.bind.annotation.ResponseStatus;

@RestController
@RequestMapping("/api/v1/responses")
@RequiredArgsConstructor
public class ResponseController {

    private final ResponseService responseService;

    // 생산, 품질 공통 조회(삭제된 기록 제외)
    @GetMapping
    public ListResponse<ResponseListItem> search(@ModelAttribute ResponseSearchCondition cond,
                                                 @ModelAttribute PageQuery page) {
        return responseService.search(cond, page);
    }

    // 생산 담당자 본인의 DRAFT·REJECTED 기록만
    @PatchMapping("/{id}")
    @PreAuthorize("hasRole('PRODUCTION')")
    public ResponseRecordResponse update(@PathVariable Long id, @Valid @RequestBody UpdateResponseRequest request,
                                         @AuthenticationPrincipal Jwt jwt) {
        return responseService.update(id, Long.valueOf(jwt.getSubject()), request);
    }

    // 생산, 품질 공통 조회. 삭제된 기록이면 404. 검토 이력(reviews)도 함께
    @GetMapping("/{id}")
    public ResponseDetailResponse  getDetail(@PathVariable Long id) {
        return responseService.getDetail(id);
    }

    // 생산 담당자만. 그중에서도 대응 건 담당자 본인인지는 Service에서 확인
    @PostMapping
    @PreAuthorize("hasRole('PRODUCTION')")
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseRecordResponse create(@Valid @RequestBody CreateResponseRequest request,
                                         @AuthenticationPrincipal Jwt jwt) {
        return responseService.create(Long.valueOf(jwt.getSubject()), request);
    }

    // 생산 담당자 본인의 작성 중(DRAFT) 기록만. 행은 남기고 삭제 표시만 한다
    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('PRODUCTION')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id, @RequestParam int version, @AuthenticationPrincipal Jwt jwt) {
        responseService.delete(id, Long.valueOf(jwt.getSubject()), version);
    }

    // 생산 담당자 본인의 DRAFT·REJECTED 기록을 품질 담당자에게 검토 요청
    @PostMapping("/{id}/submit")
    @PreAuthorize("hasRole('PRODUCTION')")
    public ResponseRecordResponse submit(@PathVariable Long id, @Valid @RequestBody SubmitResponseRequest request,
                                         @AuthenticationPrincipal Jwt jwt) {
        return responseService.submit(id, Long.valueOf(jwt.getSubject()), request.version());
    }


    // 품질 담당자만. 제출된(SUBMITTED) 기록을 승인하거나 사유와 함께 반려
    @PostMapping("/{id}/review")
    @PreAuthorize("hasRole('QUALITY')")
    public ReviewResultResponse review(@PathVariable Long id, @Valid @RequestBody ReviewResponseRequest request,
                                       @AuthenticationPrincipal Jwt jwt) {
        return responseService.review(id, Long.valueOf(jwt.getSubject()), request);
    }
}