package com.lineye.lineye_be.product.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

// A42 요청. version은 대응 건의 version
public record LinkProductsRequest(
        @NotNull(message = "버전을 입력해 주세요.")
        Integer version,

        @NotEmpty(message = "연결할 제품을 선택해 주세요.")
        @Size(max = 100, message = "제품은 한 번에 100개까지 연결할 수 있습니다.")
        List<@NotBlank(message = "제품 id를 입력해 주세요.") String> productIds,

        @NotBlank(message = "연결 사유를 입력해 주세요.")
        @Size(max = 4000, message = "연결 사유는 4000자 이하로 입력해 주세요.")
        String reason
) {
}