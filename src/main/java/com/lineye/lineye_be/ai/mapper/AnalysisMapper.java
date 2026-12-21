package com.lineye.lineye_be.ai.mapper;

import com.lineye.lineye_be.ai.dto.Analysis;
import com.lineye.lineye_be.ai.dto.AnalysisSearchCondition;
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
}