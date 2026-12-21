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

    // 모의 외부 검사 기록: 보류 제품만. PASS는 좌우 체결이 모두 있어야 한다. 상태는 HOLD 그대로
    @Transactional
    public InspectionResultResponse inspect(String id, Long inspectorId, InspectionRequest request) {
        Product product = findProduct(id);
        if (product.getStatus() != ProductStatus.HOLD) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "보류된 제품만 검사 결과를 기록할 수 있습니다.");
        }
        if (request.result() == InspectionResult.PASS && !bothSidesDone(product)) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "좌우 체결이 모두 끝나야 PASS를 기록할 수 있습니다.");
        }
        if (product.getVersion() != request.version() || productMapper.inspect(id, request.version()) == 0) {
            throw new BusinessException(ErrorCode.VERSION_CONFLICT);
        }

        Inspection inspection = new Inspection();
        inspection.setProductId(id);
        inspection.setInspectorId(inspectorId);
        inspection.setResult(request.result().name());
        inspection.setNote(request.note());
        productMapper.insertInspection(inspection);
        productMapper.insertEvent(id, inspectorId, null, inspection.getId(), QualityEventType.INSPECT,
                ProductStatus.HOLD, ProductStatus.HOLD, request.note());

        return new InspectionResultResponse(
                ProductDetailResponse.InspectionItem.from(productMapper.findInspection(inspection.getId())),
                ProductResponse.from(findProduct(id)));
    }

    // 사용 승인: 좌우 완료 + (READY 또는 HOLD+최신 검사 PASS) / 폐기: HOLD + 최신 검사 FAIL
    // 검사 안 함·INCONCLUSIVE면 보류 유지(409). 자동 폐기는 하지 않는다
    @Transactional
    public ProductResponse dispose(String id, Long actorId, DispositionRequest request) {
        Product product = findProduct(id);
        ProductStatus from = product.getStatus();
        if (isClosed(from)) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "이미 사용 승인되었거나 폐기된 제품입니다.");
        }
        boolean approve = request.decision() == DispositionDecision.APPROVE;
        if (approve) {
            checkApprovable(product);
        } else {
            checkScrappable(product);
        }

        ProductStatus to = approve ? ProductStatus.APPROVED : ProductStatus.SCRAPPED;
        if (product.getVersion() != request.version() || productMapper.dispose(id, request.version(), from, to) == 0) {
            throw new BusinessException(ErrorCode.VERSION_CONFLICT);
        }
        productMapper.insertEvent(id, actorId, null, null,
                approve ? QualityEventType.APPROVE : QualityEventType.SCRAP, from, to, request.reason());
        return ProductResponse.from(findProduct(id));
    }

    private void checkApprovable(Product product) {
        if (!bothSidesDone(product)) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "좌우 체결이 모두 끝나야 사용 승인할 수 있습니다.");
        }
        if (product.getStatus() == ProductStatus.READY) {
            return;
        }
        if (product.getStatus() != ProductStatus.HOLD || !isLatestInspection(product.getId(), InspectionResult.PASS)) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "최신 검사 결과가 PASS인 보류 제품만 사용 승인할 수 있습니다.");
        }
    }

    private void checkScrappable(Product product) {
        if (product.getStatus() != ProductStatus.HOLD || !isLatestInspection(product.getId(), InspectionResult.FAIL)) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "최신 검사 결과가 FAIL인 보류 제품만 폐기할 수 있습니다.");
        }
    }

    private boolean isLatestInspection(String productId, InspectionResult expected) {
        return expected.name().equals(productMapper.findLatestInspectionResult(productId));
    }

    // 좌우 체결 작업이 모두 들어왔는지 (결과 OK/NOK와 상관없이)
    private boolean bothSidesDone(Product product) {
        return product.getLeftResult() != null && product.getRightResult() != null;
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