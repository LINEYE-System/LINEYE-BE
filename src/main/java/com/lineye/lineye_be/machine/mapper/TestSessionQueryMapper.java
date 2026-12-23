package com.lineye.lineye_be.machine.mapper;

import com.lineye.lineye_be.alert.dto.Incident;
import com.lineye.lineye_be.machine.dto.TestMeasurementAverages;
import com.lineye.lineye_be.machine.dto.TestSessionQueryRow;
import com.lineye.lineye_be.machine.dto.TestSessionSearchCondition;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

@Mapper
public interface TestSessionQueryMapper {
    List<TestSessionQueryRow> search(@Param("machineId") String machineId,
                                     @Param("cond") TestSessionSearchCondition cond,
                                     @Param("limit") int limit, @Param("offset") long offset);

    long count(@Param("machineId") String machineId, @Param("cond") TestSessionSearchCondition cond);

    Optional<TestSessionQueryRow> findDetail(@Param("machineId") String machineId,
                                            @Param("sessionId") Long sessionId);

    Optional<Incident> findOpenIncident(@Param("machineId") String machineId);

    TestMeasurementAverages findBeforeAverages(@Param("machineId") String machineId,
                                               @Param("cutoff") OffsetDateTime cutoff,
                                               @Param("limit") int limit);

    TestMeasurementAverages findAfterAverages(@Param("machineId") String machineId,
                                              @Param("sessionId") Long sessionId);
}
