package com.lineye.lineye_be.report.mapper;

import com.lineye.lineye_be.report.dto.ResponseRecord;
import com.lineye.lineye_be.report.dto.ResponseStatus;
import com.lineye.lineye_be.report.dto.ReviewDecision;
import com.lineye.lineye_be.report.dto.ResponseSearchCondition;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Optional;

@Mapper
public interface ResponseMapper {

    void insert(ResponseRecord record);

    int update(ResponseRecord record);

    int softDelete(@Param("id") Long id, @Param("version") int version);

    int submit(@Param("id") Long id, @Param("version") int version);

    void insertSubmission(Long id);

    int review(@Param("id") Long id, @Param("version") int version, @Param("status") ResponseStatus status);

    int reviewSubmission(@Param("responseId") Long responseId, @Param("reviewerId") Long reviewerId,
                         @Param("decision") ReviewDecision decision, @Param("comment") String comment);

    Optional<ResponseRecord> findById(Long id);

    List<ResponseRecord> findByIncidentId(Long incidentId);

    List<ResponseRecord> search(@Param("cond") ResponseSearchCondition cond,
                                @Param("limit") int limit, @Param("offset") int offset);

    long count(@Param("cond") ResponseSearchCondition cond);

    long countAnalysis(@Param("analysisId") Long analysisId, @Param("incidentId") Long incidentId);
}