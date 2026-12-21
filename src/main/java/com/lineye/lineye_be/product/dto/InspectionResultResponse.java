package com.lineye.lineye_be.product.dto;

// A15 응답: 기록한 검사와 version이 바뀐 제품
public record InspectionResultResponse(ProductDetailResponse.InspectionItem inspection,
                                       ProductResponse product) {
}