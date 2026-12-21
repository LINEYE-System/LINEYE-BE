package com.lineye.lineye_be.product.dto;

import lombok.Getter;
import lombok.Setter;

// 영향 후보 제품 한 건: 제품 칸 + 이 대응 건에 이미 연결됐는지
@Getter
@Setter
public class RelatedProduct extends Product {
    private boolean linked;
    private String linkReason;
}