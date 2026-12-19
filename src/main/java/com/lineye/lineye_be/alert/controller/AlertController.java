package com.lineye.lineye_be.alert.controller;

import com.lineye.lineye_be.alert.dto.IncidentListItem;
import com.lineye.lineye_be.alert.dto.IncidentSearchCondition;
import com.lineye.lineye_be.alert.service.IncidentService;
import com.lineye.lineye_be.global.response.PageQuery;
import com.lineye.lineye_be.global.response.PageResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// /alerts의 id는 대응 건(incident) id다
@RestController
@RequestMapping("/api/v1/alerts")
@RequiredArgsConstructor
public class AlertController {

    private final IncidentService incidentService;

    @GetMapping
    public PageResponse<IncidentListItem> search(@ModelAttribute IncidentSearchCondition cond,
                                                 @ModelAttribute PageQuery page) {
        return incidentService.search(cond, page);
    }
}
