package com.lineye.lineye_be.alert.mapper;

import com.lineye.lineye_be.alert.dto.IncidentSearchCondition;
import com.lineye.lineye_be.alert.dto.IncidentSummary;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface IncidentMapper {

    List<IncidentSummary> search(@Param("cond") IncidentSearchCondition cond,
                                 @Param("limit") int limit, @Param("offset") int offset);

    long count(@Param("cond") IncidentSearchCondition cond);
}
