package com.lineye.lineye_be.product.service;

import com.lineye.lineye_be.alert.dto.Incident;
import com.lineye.lineye_be.alert.dto.IncidentDetailResponse;
import com.lineye.lineye_be.alert.dto.IncidentStatus;
import com.lineye.lineye_be.alert.mapper.IncidentMapper;
import com.lineye.lineye_be.global.error.BusinessException;
import com.lineye.lineye_be.global.error.ErrorCode;
import com.lineye.lineye_be.global.response.PageQuery;
import com.lineye.lineye_be.global.response.PageResponse;
import com.lineye.lineye_be.product.dto.*;
import com.lineye.lineye_be.product.mapper.ProductMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

// 대응 건의 영향 제품 (A41 조회, A42 연결·보류)
@Service
@RequiredArgsConstructor
public class RelatedProductService {

    private final ProductMapper productMapper;
    private final IncidentMapper incidentMapper;

    // 기간을 비우면 대응 건의 최초 경보 시각부터 종료 시각(끝나지 않았으면 지금)까지 (A11과 같음)
    @Transactional(readOnly = true)
    public PageResponse<RelatedProductItem> search(Long incidentId, RelatedProductCondition cond, PageQuery page) {
        Incident incident = findIncident(incidentId);
        OffsetDateTime from = cond.from() != null ? cond.from() : incident.getFirstAt();
        OffsetDateTime to = cond.to() != null ? cond.to()
                : incident.getClosedAt() != null ? incident.getClosedAt() : OffsetDateTime.now();

        List<RelatedProductItem> items = productMapper
                .findRelated(incidentId, incident.getMachineId(), from, to, page.size(), page.offset()).stream()
                .map(RelatedProductItem::from)
                .toList();
        return PageResponse.of(items, page, productMapper.countRelated(incidentId, incident.getMachineId(), from, to));
    }

    // 선택한 제품을 대응 건에 연결하고, 대기·준비였던 제품은 보류한다
    // 이미 연결된 제품은 건너뛰고, 보류·승인·폐기 제품은 연결만 한다(끝난 상태를 바꾸지 않음)
    @Transactional
    public LinkProductsResponse link(Long incidentId, Long actorId, LinkProductsRequest request) {
        Incident incident = findIncident(incidentId);
        if (incident.getStatus() == IncidentStatus.CLOSED) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "종료된 대응 건에는 제품을 연결할 수 없습니다.");
        }

        // 같은 id가 두 번 와도 한 번만. 요청 순서는 유지
        List<String> ids = new ArrayList<>(new LinkedHashSet<>(request.productIds()));
        Map<String, Product> linkable = productMapper.findLinkable(incident.getMachineId(), ids).stream()
                .collect(Collectors.toMap(Product::getId, Function.identity()));
        List<String> invalid = ids.stream().filter(id -> !linkable.containsKey(id)).toList();
        if (!invalid.isEmpty()) {
            throw BusinessException.invalidField("productIds",
                    "같은 설비의 정규 생산 제품만 연결할 수 있습니다: " + String.join(", ", invalid));
        }

        if (incident.getVersion() != request.version()
                || incidentMapper.increaseVersion(incidentId, request.version()) == 0) {
            throw new BusinessException(ErrorCode.VERSION_CONFLICT);
        }

        List<String> held = new ArrayList<>();
        for (String id : ids) {
            Product product = linkable.get(id);
            productMapper.linkToIncident(incidentId, id, request.reason(), actorId);
            if (productMapper.holdForLink(id, product.getStatus()) == 1) {
                productMapper.insertEvent(id, actorId, incidentId, null, QualityEventType.MANUAL_HOLD,
                        product.getStatus(), ProductStatus.HOLD, request.reason());
                held.add(id);
            }
        }
        return new LinkProductsResponse(IncidentDetailResponse.IncidentInfo.from(findIncident(incidentId)), held);
    }

    private Incident findIncident(Long id) {
        return incidentMapper.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "대응 건을 찾을 수 없습니다."));
    }
}