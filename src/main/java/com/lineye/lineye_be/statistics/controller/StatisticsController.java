package com.lineye.lineye_be.statistics.controller;

import com.lineye.lineye_be.statistics.dto.StatisticsCondition;
import com.lineye.lineye_be.statistics.dto.StatisticsResponse;
import com.lineye.lineye_be.statistics.service.StatisticsService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/statistics")
@RequiredArgsConstructor
public class StatisticsController {

    private final StatisticsService statisticsService;

    // 생산·품질 공통 조회
    @GetMapping
    public StatisticsResponse getStatistics(@ModelAttribute StatisticsCondition cond) {
        return statisticsService.getStatistics(cond);
    }
}