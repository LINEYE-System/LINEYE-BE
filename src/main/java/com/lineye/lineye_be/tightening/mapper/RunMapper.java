package com.lineye.lineye_be.tightening.mapper;

import com.lineye.lineye_be.tightening.dto.RunResponse;
import com.lineye.lineye_be.tightening.dto.RunSearchCondition;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface RunMapper {

    List<RunResponse> search(
            @Param("cond") RunSearchCondition cond,
            @Param("limit") int limit,
            @Param("offset") long offset
    );

    long count(@Param("cond") RunSearchCondition cond);
}
