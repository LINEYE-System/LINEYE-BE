package com.lineye.lineye_be.spc.controller;

import com.lineye.lineye_be.spc.dto.SpcChartCondition;
import com.lineye.lineye_be.spc.dto.SpcChartResponse;
import com.lineye.lineye_be.spc.service.SpcService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/machines")
@RequiredArgsConstructor
public class SpcController {

    private final SpcService spcService;

    @GetMapping("/{id}/spc")
    @PreAuthorize("hasAnyRole('PRODUCTION', 'QUALITY')")
    public SpcChartResponse getChart(
            @PathVariable("id") String machineId,
            @Valid @ModelAttribute SpcChartCondition condition
    ) {
        return spcService.getChart(machineId, condition);
    }
}
