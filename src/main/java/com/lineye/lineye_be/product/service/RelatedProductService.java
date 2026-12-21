package com.lineye.lineye_be.product.service;

import com.lineye.lineye_be.alert.dto.Incident;
import com.lineye.lineye_be.alert.mapper.IncidentMapper;
import com.lineye.lineye_be.global.error.BusinessException;
import com.lineye.lineye_be.global.error.ErrorCode;
import com.lineye.lineye_be.global.response.PageQuery;
import com.lineye.lineye_be.global.response.PageResponse;
import com.lineye.lineye_be.product.dto.RelatedProductCondition;
import com.lineye.lineye_be.product.dto.RelatedProductItem;
import com.lineye.lineye_be.product.mapper.ProductMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;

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

    private Incident findIncident(Long id) {
        return incidentMapper.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "대응 건을 찾을 수 없습니다."));
    }
}