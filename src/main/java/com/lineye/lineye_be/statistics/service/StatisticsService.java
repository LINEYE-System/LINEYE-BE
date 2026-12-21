package com.lineye.lineye_be.statistics.service;

import com.lineye.lineye_be.global.error.BusinessException;
import com.lineye.lineye_be.statistics.dto.StatisticsCondition;
import com.lineye.lineye_be.statistics.dto.StatisticsQuery;
import com.lineye.lineye_be.statistics.dto.StatisticsResponse;
import com.lineye.lineye_be.statistics.mapper.StatisticsMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

@Service
@RequiredArgsConstructor
public class StatisticsService {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final int DEFAULT_DAYS = 7;

    private final StatisticsMapper statisticsMapper;

    // 집계 4번이 같은 시점의 DB를 보도록 한 트랜잭션
    @Transactional(readOnly = true)
    public StatisticsResponse getStatistics(StatisticsCondition cond) {
        StatisticsQuery query = resolve(cond);
        return new StatisticsResponse(query.from(), query.to(), query.machineId(),
                statisticsMapper.countRuns(query), statisticsMapper.countProducts(query),
                statisticsMapper.countSpc(query), statisticsMapper.countAlerts(query));
    }

    // 기간을 비우면 최근 7일: to = 지금(초 단위), from = to 날짜(KST)의 0시에서 6일 전
    private StatisticsQuery resolve(StatisticsCondition cond) {
        OffsetDateTime to = cond.to() != null ? cond.to() : OffsetDateTime.now(KST).truncatedTo(ChronoUnit.SECONDS);
        OffsetDateTime from = cond.from() != null ? cond.from()
                : to.atZoneSameInstant(KST).toLocalDate().minusDays(DEFAULT_DAYS - 1)
                .atStartOfDay(KST).toOffsetDateTime();
        if (!from.isBefore(to)) {
            throw BusinessException.invalidField("from", "시작 시각은 끝 시각보다 앞이어야 합니다.");
        }
        return new StatisticsQuery(cond.machineId(), from, to);
    }
}