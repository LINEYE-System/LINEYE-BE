package com.lineye.lineye_be.tightening.controller;

import com.lineye.lineye_be.global.response.PageQuery;
import com.lineye.lineye_be.tightening.dto.RunDetailResponse;
import com.lineye.lineye_be.tightening.dto.RunListResponse;
import com.lineye.lineye_be.tightening.dto.RunSearchCondition;
import com.lineye.lineye_be.tightening.service.RunService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/runs")
@RequiredArgsConstructor
public class RunController {

    private final RunService runService;

    @GetMapping
    public RunListResponse search(
            @Valid @ModelAttribute RunSearchCondition cond,
            @ModelAttribute PageQuery page
    ) {
        return runService.search(cond, page);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('PRODUCTION', 'QUALITY')")
    public RunDetailResponse getDetail(
            @PathVariable("id") String runId
    ) {

        return runService.getDetail(runId);
    }
}
