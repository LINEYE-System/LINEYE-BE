package com.lineye.lineye_be.product.dto;

import org.springframework.format.annotation.DateTimeFormat;

import java.time.OffsetDateTime;

// A12 검색 조건. productId는 일부만 넣어도 찾음, 기간 [from, to)는 제품 생성 시각 기준
public record ProductSearchCondition(
        String machineId,
        String productId,
        ProductStatus status,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime from,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime to) {
}