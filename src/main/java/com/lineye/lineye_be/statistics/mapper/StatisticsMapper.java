package com.lineye.lineye_be.statistics.mapper;

import com.lineye.lineye_be.statistics.dto.*;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

// 품질 통계 집계. 모두 정규 생산만, 기간 [from, to)
@Mapper
public interface StatisticsMapper {

    RunCounts countRuns(StatisticsQuery query);

    SpcCounts countSpc(StatisticsQuery query);

    ProductCounts countProducts(StatisticsQuery query);

    AlertCounts countAlerts(StatisticsQuery query);

    // 추이: 작업·경보가 있는 구간만 나온다 (빈 구간은 Service가 채움)
    List<RunBucket> countRunsByBucket(StatisticsQuery query);

    List<AlertBucket> countAlertsByBucket(StatisticsQuery query);
}