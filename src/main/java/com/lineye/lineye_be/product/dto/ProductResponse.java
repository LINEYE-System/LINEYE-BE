package com.lineye.lineye_be.product.dto;

import java.time.OffsetDateTime;

// 제품 응답 (A12 목록 항목, A13 product, A14·A16 응답). 제품 id는 원래 값(P-001) 그대로
public record ProductResponse(String id, String machineId, ProductStatus status,
                              String leftResult, String rightResult, String holdReason,
                              OffsetDateTime createdAt, int version) {

    public static ProductResponse from(Product p) {
        return new ProductResponse(p.getId(), p.getMachineId(), p.getStatus(), p.getLeftResult(),
                p.getRightResult(), p.getHoldReason(), p.getCreatedAt(), p.getVersion());
    }
}