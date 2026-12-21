package com.lineye.lineye_be.ai.mapper;

import com.lineye.lineye_be.ai.dto.Analysis;
import com.lineye.lineye_be.ai.dto.AnalysisSearchCondition;
import com.lineye.lineye_be.ai.dto.AnalysisStatus;
import com.lineye.lineye_be.ai.dto.IncidentState;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Optional;

@Mapper
public interface AnalysisMapper {

    Optional<Analysis> findById(Long id);

    List<Analysis> search(@Param("cond") AnalysisSearchCondition cond,
                          @Param("limit") int limit, @Param("offset") int offset);

    long count(@Param("cond") AnalysisSearchCondition cond);

    // A08 대응 건 상세의 analyses[] (요청 순서대로)
    List<Analysis> findByIncidentId(Long incidentId);

    boolean existsMachine(String machineId);

    Optional<IncidentState> findIncidentState(Long incidentId);

    void insert(Analysis analysis);

    // PENDING인 분석만 결과로 바꾼다 (바뀐 행 수)
    int complete(@Param("id") Long id, @Param("status") AnalysisStatus status,
                 @Param("response") String response, @Param("errorCode") String errorCode);
}