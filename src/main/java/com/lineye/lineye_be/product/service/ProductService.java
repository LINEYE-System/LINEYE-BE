package com.lineye.lineye_be.product.service;

import com.lineye.lineye_be.global.error.BusinessException;
import com.lineye.lineye_be.global.error.ErrorCode;
import com.lineye.lineye_be.global.response.ListResponse;
import com.lineye.lineye_be.global.response.PageQuery;
import com.lineye.lineye_be.product.dto.*;
import com.lineye.lineye_be.product.mapper.ProductMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ProductService {

    private final ProductMapper productMapper;

    @Transactional(readOnly = true)
    public ListResponse<ProductResponse> search(ProductSearchCondition cond, PageQuery page) {
        List<ProductResponse> items = productMapper.search(cond, page.size(), page.offset()).stream()
                .map(ProductResponse::from)
                .toList();
        return new ListResponse<>(items, productMapper.count(cond));
    }

    @Transactional(readOnly = true)
    public ProductDetailResponse getDetail(String id) {
        ProductResponse product = ProductResponse.from(findProduct(id));
        return new ProductDetailResponse(product,
                productMapper.findRuns(id).stream().map(ProductDetailResponse.RunItem::from).toList(),
                productMapper.findAlerts(id).stream().map(ProductDetailResponse.AlertItem::from).toList(),
                productMapper.findInspections(id).stream().map(ProductDetailResponse.InspectionItem::from).toList(),
                productMapper.findQualityEvents(id).stream().map(ProductDetailResponse.QualityEventItem::from).toList());
    }

    private Product findProduct(String id) {
        return productMapper.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "제품을 찾을 수 없습니다."));
    }
}