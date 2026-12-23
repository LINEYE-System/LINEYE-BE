package com.lineye.lineye_be.machine.mapper;

import com.lineye.lineye_be.alert.dto.Incident;
import com.lineye.lineye_be.machine.dto.TestRunSummary;
import com.lineye.lineye_be.machine.dto.TestSession;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.OffsetDateTime;
import java.util.Optional;

@Mapper
public interface TestSessionMapper {

    Optional<Incident> findOpenIncident(@Param("machineId") String machineId);

    Optional<TestSession> findActiveSession(@Param("machineId") String machineId);

    Optional<TestSession> findLatestSession(@Param("incidentId") Long incidentId);

    Optional<TestSession> findById(@Param("sessionId") Long sessionId,
                                   @Param("machineId") String machineId);

    void insertSession(TestSession session);

    void startSession(@Param("sessionId") Long sessionId,
                      @Param("startedAt") OffsetDateTime startedAt);

    TestRunSummary summarize(@Param("sessionId") Long sessionId);

    void finishSession(@Param("sessionId") Long sessionId, @Param("status") String status,
                       @Param("endedAt") OffsetDateTime endedAt, @Param("stopConfirmed") boolean stopConfirmed,
                       @Param("checks") String checks);
}
