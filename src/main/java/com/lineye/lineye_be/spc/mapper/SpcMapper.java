package com.lineye.lineye_be.spc.mapper;

import com.lineye.lineye_be.ingest.dto.TighteningRunRequest;
import com.lineye.lineye_be.spc.dto.PreviousSpcValue;
import com.lineye.lineye_be.spc.dto.SpcBaseline;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import com.lineye.lineye_be.spc.dto.SpcEvaluationResult.MetricEvaluation;

import java.util.List;

@Mapper
public interface SpcMapper {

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
