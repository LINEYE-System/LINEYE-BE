package com.lineye.lineye_be.report.mapper;

import com.lineye.lineye_be.report.dto.ResponseRecord;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Optional;

@Mapper
public interface ResponseMapper {

    void insert(ResponseRecord record);

    Optional<ResponseRecord> findById(Long id);

    long countAnalysis(@Param("analysisId") Long analysisId, @Param("incidentId") Long incidentId);
}