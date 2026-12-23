package com.lineye.lineye_be.product.service;

import com.lineye.lineye_be.ingest.dto.TighteningRunRequest;
import com.lineye.lineye_be.product.dto.ProductRun;
import com.lineye.lineye_be.product.dto.ProductStatus;
import com.lineye.lineye_be.product.dto.QualityEventType;
import com.lineye.lineye_be.product.mapper.ProductMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ProductQualityService {

    private final ProductMapper productMapper;

    @Transactional(propagation = Propagation.MANDATORY)
    public void evaluate(TighteningRunRequest request) {
        // 시험 가동 결과는 시험 세션에서 판정하며 정규 생산 품질 업무에는 포함하지 않는다.
        if (!"PRODUCTION".equals(request.mode())) {
            return;
        }

        String productId = request.productId();
        List<ProductRun> runs = productMapper.findRuns(productId);
        String holdReason = determineHoldReason(runs);

        if (holdReason != null) {
            holdProduct(request, holdReason);
        } else if (runs.size() == 2 && productMapper.markReady(productId) == 1) {
            productMapper.insertEvent(productId, null, null, null, QualityEventType.READY,
                    ProductStatus.WAITING, ProductStatus.READY, "좌우 체결 완료·정상");
        }
    }

    private String determineHoldReason(List<ProductRun> runs) {
        if (runs.stream().anyMatch(run -> "NOK".equals(run.getResult()))) {
            return "자동 보류: NOK";
        }
        if (runs.stream().anyMatch(run -> "ABNORMAL".equals(run.getSpcStatus()))) {
            return "자동 보류: SPC 이상";
        }
        if (runs.stream().anyMatch(run -> "NOT_EVALUATED".equals(run.getSpcStatus()))) {
            return "자동 보류: SPC 평가 불가";
        }
        return null;
    }

    private void holdProduct(TighteningRunRequest request, String reason) {
        String productId = request.productId();
        Long incidentId = productMapper.findOpenIncidentForProduct(productId, request.machineId())
                .orElse(null);
        ProductStatus from = productMapper.lockStatus(productId);

        if (from == ProductStatus.APPROVED || from == ProductStatus.SCRAPPED) {
            return;
        }

        // 상태가 바뀌는 첫 자동 보류에서만 이력과 version을 갱신한다.
        if (productMapper.holdForLink(productId, from) == 1) {
            productMapper.insertEvent(productId, null, incidentId, null, QualityEventType.AUTO_HOLD,
                    from, ProductStatus.HOLD, reason);
        }

        if (incidentId != null) {
            productMapper.linkToIncident(incidentId, productId, reason, null);
        }
    }
}
