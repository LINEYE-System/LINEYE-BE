package com.lineye.lineye_be.machine.controller;

import com.lineye.lineye_be.global.response.PageQuery;
import com.lineye.lineye_be.machine.dto.TestSessionDetailResponse;
import com.lineye.lineye_be.machine.dto.TestSessionListResponse;
import com.lineye.lineye_be.machine.dto.TestSessionSearchCondition;
import com.lineye.lineye_be.machine.service.TestSessionQueryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/machines/{machineId}/test-sessions")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('PRODUCTION', 'QUALITY')")
public class TestSessionQueryController {
    private final TestSessionQueryService queryService;

    @GetMapping
    public TestSessionListResponse search(@PathVariable("machineId") String machineId,
                                          @Valid @ModelAttribute TestSessionSearchCondition cond,
                                          @ModelAttribute PageQuery page) {
        return queryService.search(machineId, cond, page);
    }

    @GetMapping("/{testSessionId}")
    public TestSessionDetailResponse getDetail(@PathVariable("machineId") String machineId,
                                               @PathVariable("testSessionId") Long testSessionId) {
        return queryService.getDetail(machineId, testSessionId);
    }
}
