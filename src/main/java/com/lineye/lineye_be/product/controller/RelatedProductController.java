package com.lineye.lineye_be.product.controller;

import com.lineye.lineye_be.global.response.PageQuery;
import com.lineye.lineye_be.global.response.PageResponse;
import com.lineye.lineye_be.product.dto.RelatedProductCondition;
import com.lineye.lineye_be.product.dto.RelatedProductItem;
import com.lineye.lineye_be.product.service.RelatedProductService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

// 주소는 대응 건(/alerts/{id}) 아래지만 다루는 대상이 제품이라 product 패키지에 둔다
@RestController
@RequestMapping("/api/v1/alerts/{id}/related-products")
@RequiredArgsConstructor
public class RelatedProductController {

    private final RelatedProductService relatedProductService;

    // 생산·품질 공통 조회. 같은 설비·기간의 후보 제품 + 이미 연결된 제품
    @GetMapping
    public PageResponse<RelatedProductItem> search(@PathVariable Long id,
                                                   @ModelAttribute RelatedProductCondition cond,
                                                   @ModelAttribute PageQuery page) {
        return relatedProductService.search(id, cond, page);
    }
}