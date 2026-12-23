package com.lineye.lineye_be.alert.mapper;

import com.lineye.lineye_be.alert.dto.*;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

@Mapper
public interface IncidentMapper {

    void upsertOpenIncident(@Param("machineId") String machineId,
                            @Param("occurredAt") OffsetDateTime occurredAt);

    long findOpenIncidentId(@Param("machineId") String machineId);

    void insertAlert(@Param("incidentId") long incidentId, @Param("runId") String runId,
                     @Param("type") AlertType type, @Param("metrics") String metrics,
                     @Param("occurredAt") OffsetDateTime occurredAt);

    List<IncidentSummary> search(@Param("cond") IncidentSearchCondition cond,
                                 @Param("limit") int limit, @Param("offset") int offset);

    long count(@Param("cond") IncidentSearchCondition cond);

    Optional<Incident> findById(Long id);

    List<Alert> findAlerts(Long incidentId);

    List<RunSummary> findRuns(Long incidentId);

    long countProducts(Long incidentId);

    long countActiveResponses(Long incidentId);

    int claim(@Param("id") Long id, @Param("memberId") Long memberId, @Param("version") int version);

    int markSubmitted(@Param("id") Long id);

    int markReviewed(@Param("id") Long id, @Param("status") IncidentStatus status);

    int increaseVersion(@Param("id") Long id, @Param("version") int version);

    String findMachineState(String machineId);

    void insertDecision(@Param("incidentId") Long incidentId, @Param("actorId") Long actorId,
                        @Param("reason") String reason);

    List<ProductionDecision> findDecisions(Long incidentId);

    boolean hasCloseGround(Long id);

    long countHeldProducts(Long incidentId);

    int close(@Param("incident") Incident incident, @Param("memberId") Long memberId, @Param("reason") String reason);

    List<RunSummary> findRelatedRuns(@Param("machineId") String machineId, @Param("from") OffsetDateTime from,
                                     @Param("to") OffsetDateTime to, @Param("limit") int limit, @Param("offset") int offset);

    long countRelatedRuns(@Param("machineId") String machineId, @Param("from") OffsetDateTime from,
                          @Param("to") OffsetDateTime to);
}
