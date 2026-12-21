package com.lineye.lineye_be.product.dto;

import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

// 제품 한 건 (product + 좌우 체결 결과 + 보류 사유)
@Getter
@Setter
public class Product {
    private String id;
    private String machineId;
    private ProductStatus status;
    private String leftResult;   // 왼쪽 체결 결과 OK/NOK, 아직 없으면 null
    private String rightResult;
    private String holdReason;   // HOLD일 때만: 가장 최근 보류 사유
    private OffsetDateTime createdAt;
    private int version;
}