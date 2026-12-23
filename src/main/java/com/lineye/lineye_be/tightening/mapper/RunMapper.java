package com.lineye.lineye_be.tightening.mapper;

import com.lineye.lineye_be.alert.dto.Alert;
import com.lineye.lineye_be.tightening.dto.RunDetailResponse;
import com.lineye.lineye_be.tightening.dto.RunResponse;
import com.lineye.lineye_be.tightening.dto.RunSearchCondition;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Optional;

@Mapper
public interface RunMapper {

    List<RunResponse> search(
            @Param("cond") RunSearchCondition cond,
            @Param("limit") int limit,
            @Param("offset") long offset
    );

    long count(@Param("cond") RunSearchCondition cond);

    Optional<RunResponse> findById(
            @Param("runId") String runId
    );

    List<RunDetailResponse.StepItem> findSteps(
            @Param("runId") String runId
    );

    List<RunDetailResponse.EvaluationItem> findEvaluations(
            @Param("runId") String runId
    );

    List<Alert> findAlerts(
            @Param("runId") String runId
    );
}
