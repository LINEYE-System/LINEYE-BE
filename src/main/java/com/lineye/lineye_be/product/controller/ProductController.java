package com.lineye.lineye_be.product.controller;

import com.lineye.lineye_be.global.response.ListResponse;
import com.lineye.lineye_be.global.response.PageQuery;
import com.lineye.lineye_be.product.dto.*;
import com.lineye.lineye_be.product.service.ProductService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/products")
@RequiredArgsConstructor
public class ProductController {

    private final ProductService productService;

    // 생산·품질 공통 조회. 시험 가동 제품은 빠진다
    @GetMapping
    public ListResponse<ProductResponse> search(@ModelAttribute ProductSearchCondition cond,
                                                @ModelAttribute PageQuery page) {
        return productService.search(cond, page);
    }

    // 생산·품질 공통 조회. 좌우 작업, 경보, 검사, 품질 이벤트를 함께
    @GetMapping("/{id}")
    public ProductDetailResponse getDetail(@PathVariable String id) {
        return productService.getDetail(id);
    }


    // 품질 담당자만. 대기·준비 제품을 보류하거나, 이미 보류된 제품에 사유를 추가
    @PostMapping("/{id}/hold")
    @PreAuthorize("hasRole('QUALITY')")
    public ProductResponse hold(@PathVariable String id, @Valid @RequestBody HoldRequest request,
                                @AuthenticationPrincipal Jwt jwt) {
        return productService.hold(id, Long.valueOf(jwt.getSubject()), request);
    }


    // 품질 담당자만. 보류 제품의 모의 외부 검사 결과(PASS/FAIL/INCONCLUSIVE)와 근거를 기록
    @PostMapping("/{id}/inspections")
    @PreAuthorize("hasRole('QUALITY')")
    @ResponseStatus(HttpStatus.CREATED)
    public InspectionResultResponse inspect(@PathVariable String id, @Valid @RequestBody InspectionRequest request,
                                            @AuthenticationPrincipal Jwt jwt) {
        return productService.inspect(id, Long.valueOf(jwt.getSubject()), request);
    }

    // 품질 담당자만. 검사 결과와 근거를 확인한 뒤 사용 승인(APPROVE) 또는 폐기(SCRAP)
    @PostMapping("/{id}/disposition")
    @PreAuthorize("hasRole('QUALITY')")
    public ProductResponse dispose(@PathVariable String id, @Valid @RequestBody DispositionRequest request,
                                   @AuthenticationPrincipal Jwt jwt) {
        return productService.dispose(id, Long.valueOf(jwt.getSubject()), request);
    }
}