package com.lineye.lineye_be.product.dto;

import com.lineye.lineye_be.alert.dto.IncidentDetailResponse;

import java.util.List;

// A42 응답: version이 바뀐 대응 건 + 이번 요청으로 새로 보류된 제품 (이미 보류·승인·폐기였던 제품은 빠짐)
public record LinkProductsResponse(IncidentDetailResponse.IncidentInfo incident, List<String> heldProductIds) {
}