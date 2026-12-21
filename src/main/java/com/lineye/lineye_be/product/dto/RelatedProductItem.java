package com.lineye.lineye_be.product.dto;

import com.fasterxml.jackson.annotation.JsonUnwrapped;

// A41 항목: 제품 칸(평평하게) + 연결 여부. 보류 여부는 status로 따로 본다
public record RelatedProductItem(@JsonUnwrapped ProductResponse product, boolean linked, String linkReason) {

    public static RelatedProductItem from(RelatedProduct p) {
        return new RelatedProductItem(ProductResponse.from(p), p.isLinked(), p.getLinkReason());
    }
}