package com.lineye.lineye_be.alert.controller;

import com.lineye.lineye_be.alert.dto.IncidentDetailResponse;
import com.lineye.lineye_be.alert.dto.IncidentListItem;
import com.lineye.lineye_be.alert.dto.IncidentSearchCondition;
import com.lineye.lineye_be.alert.service.IncidentService;
import com.lineye.lineye_be.global.response.PageQuery;
import com.lineye.lineye_be.global.response.PageResponse;
import com.lineye.lineye_be.member.dto.Role;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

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

    @GetMapping("/{id}")
    public IncidentDetailResponse getDetail(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        return incidentService.getDetail(id, Long.valueOf(jwt.getSubject()), Role.valueOf(jwt.getClaimAsString("role")));
    }
}
