package com.lineye.lineye_be.statistics.mapper;

import com.lineye.lineye_be.statistics.dto.AlertCounts;
import com.lineye.lineye_be.statistics.dto.ProductCounts;
import com.lineye.lineye_be.statistics.dto.RunCounts;
import com.lineye.lineye_be.statistics.dto.SpcCounts;
import com.lineye.lineye_be.statistics.dto.StatisticsQuery;
import org.apache.ibatis.annotations.Mapper;

// 품질 통계 집계. 모두 정규 생산만, 기간 [from, to)
@Mapper
public interface StatisticsMapper {

    RunCounts countRuns(StatisticsQuery query);

    SpcCounts countSpc(StatisticsQuery query);

    ProductCounts countProducts(StatisticsQuery query);

    AlertCounts countAlerts(StatisticsQuery query);
}