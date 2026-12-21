package com.lineye.lineye_be.statistics.service;

import com.lineye.lineye_be.global.error.BusinessException;
import com.lineye.lineye_be.statistics.dto.*;
import com.lineye.lineye_be.statistics.mapper.StatisticsMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class StatisticsService {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final int DEFAULT_DAYS = 7;

    private final StatisticsMapper statisticsMapper;

    // 집계 여러 번이 같은 시점의 DB를 보도록 한 트랜잭션
    @Transactional(readOnly = true)
    public StatisticsResponse getStatistics(StatisticsCondition cond) {
        StatisticsQuery query = resolve(cond);
        return new StatisticsResponse(query.from(), query.to(), query.machineId(), query.bucket(),
                statisticsMapper.countRuns(query), statisticsMapper.countProducts(query),
                statisticsMapper.countSpc(query), statisticsMapper.countAlerts(query),
                series(query));
    }

    // 기간을 비우면 최근 7일: to = 지금(초 단위), from = to 날짜(KST)의 0시에서 6일 전. 단위를 비우면 DAY
    private StatisticsQuery resolve(StatisticsCondition cond) {
        OffsetDateTime to = cond.to() != null ? cond.to() : OffsetDateTime.now(KST).truncatedTo(ChronoUnit.SECONDS);
        OffsetDateTime from = cond.from() != null ? cond.from()
                : to.atZoneSameInstant(KST).toLocalDate().minusDays(DEFAULT_DAYS - 1)
                .atStartOfDay(KST).toOffsetDateTime();
        StatisticsBucket bucket = cond.bucket() != null ? cond.bucket() : StatisticsBucket.DAY;
        if (!from.isBefore(to)) {
            throw BusinessException.invalidField("from", "시작 시각은 끝 시각보다 앞이어야 합니다.");
        }
        if (Duration.between(from, to).compareTo(Duration.ofDays(bucket.getMaxDays())) > 0) {
            throw BusinessException.invalidField("bucket",
                    bucket + " 단위는 " + bucket.getMaxDays() + "일까지 조회할 수 있습니다.");
        }
        return new StatisticsQuery(cond.machineId(), from, to, bucket);
    }

    // DB는 작업·경보가 있는 구간만 준다. 차트가 끊기지 않게 from~to의 모든 구간을 만들고 없는 구간은 0으로
    private List<SeriesPoint> series(StatisticsQuery query) {
        Map<LocalDateTime, RunBucket> runs = statisticsMapper.countRunsByBucket(query).stream()
                .collect(Collectors.toMap(RunBucket::start, Function.identity()));
        Map<LocalDateTime, Long> alerts = statisticsMapper.countAlertsByBucket(query).stream()
                .collect(Collectors.toMap(AlertBucket::start, AlertBucket::alertTotal));

        ChronoUnit unit = query.bucket() == StatisticsBucket.HOUR ? ChronoUnit.HOURS : ChronoUnit.DAYS;
        LocalDateTime end = query.to().atZoneSameInstant(KST).toLocalDateTime();
        List<SeriesPoint> points = new ArrayList<>();
        for (LocalDateTime start = query.from().atZoneSameInstant(KST).toLocalDateTime().truncatedTo(unit);
             start.isBefore(end); start = start.plus(1, unit)) {
            RunBucket run = runs.get(start);
            long total = run == null ? 0 : run.runTotal();
            long nok = run == null ? 0 : run.runNok();
            points.add(new SeriesPoint(start.atZone(KST).toOffsetDateTime(), total, nok, rate(nok, total),
                    run == null ? 0 : run.spcAbnormal(), alerts.getOrDefault(start, 0L)));
        }
        return points;
    }

    // 분모가 0이면 null, 아니면 소수 4자리 (SQL의 ROUND(… / NULLIF(…, 0), 4)와 같은 규칙)
    private static Double rate(long numerator, long denominator) {
        return denominator == 0 ? null : Math.round(numerator * 10000.0 / denominator) / 10000.0;
    }
}