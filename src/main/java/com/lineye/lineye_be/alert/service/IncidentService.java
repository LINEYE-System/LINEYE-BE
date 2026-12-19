package com.lineye.lineye_be.alert.service;

import com.lineye.lineye_be.alert.dto.IncidentListItem;
import com.lineye.lineye_be.alert.dto.IncidentSearchCondition;
import com.lineye.lineye_be.alert.mapper.IncidentMapper;
import com.lineye.lineye_be.global.response.PageQuery;
import com.lineye.lineye_be.global.response.PageResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class IncidentService {

    private final IncidentMapper incidentMapper;

    @Transactional(readOnly = true)
    public PageResponse<IncidentListItem> search(IncidentSearchCondition cond, PageQuery page) {
        List<IncidentListItem> items = incidentMapper.search(cond, page.size(), page.offset()).stream()
                .map(IncidentListItem::from)
                .toList();
        return PageResponse.of(items, page, incidentMapper.count(cond));
    }
}
