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

    // 보류: 대기·준비 → HOLD, 이미 HOLD면 사유만 추가(상태 그대로, 이력·version은 늘어남)
    @Transactional
    public ProductResponse hold(String id, Long actorId, HoldRequest request) {
        Product product = findProduct(id);
        if (isClosed(product.getStatus())) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "사용 승인되었거나 폐기된 제품은 보류할 수 없습니다.");
        }
        if (product.getVersion() != request.version() || productMapper.hold(id, request.version()) == 0) {
            throw new BusinessException(ErrorCode.VERSION_CONFLICT);
        }
        productMapper.insertEvent(id, actorId, null, null, QualityEventType.MANUAL_HOLD,
                product.getStatus(), ProductStatus.HOLD, request.reason());
        return ProductResponse.from(findProduct(id));
    }

    // 끝난 상태(사용 승인·폐기)는 더 바꿀 수 없다
    private boolean isClosed(ProductStatus status) {
        return status == ProductStatus.APPROVED || status == ProductStatus.SCRAPPED;
    }

    private Product findProduct(String id) {
        return productMapper.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "제품을 찾을 수 없습니다."));
    }
}