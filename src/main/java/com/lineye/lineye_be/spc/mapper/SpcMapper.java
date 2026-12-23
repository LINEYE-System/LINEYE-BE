package com.lineye.lineye_be.spc.mapper;

import com.lineye.lineye_be.ingest.dto.TighteningRunRequest;
import com.lineye.lineye_be.spc.dto.PreviousSpcValue;
import com.lineye.lineye_be.spc.dto.SpcBaseline;
import com.lineye.lineye_be.spc.dto.SpcChartCondition;
import com.lineye.lineye_be.spc.dto.SpcChartResponse.Point;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import com.lineye.lineye_be.spc.dto.SpcEvaluationResult.MetricEvaluation;

import java.util.List;
import java.util.Optional;

@Mapper
public interface SpcMapper {

    Optional<String> findProgramKey(
            @Param("machineId") String machineId
    );

    List<Point> findChartPoints(
            @Param("machineId") String machineId,
            @Param("programKey") String programKey,
            @Param("baselineId") Long baselineId,
            @Param("condition") SpcChartCondition condition
    );

    List<SpcBaseline> findLatestBaselines(
            @Param("programKey") String programKey,
            @Param("position") String position
    );

    List<PreviousSpcValue> findPreviousValues(
            @Param("request") TighteningRunRequest request,
            @Param("programKey") String programKey
    );

    void insertEvaluations(
            @Param("runId") String runId,
            @Param("evaluations") List<MetricEvaluation> evaluations
    );
}
