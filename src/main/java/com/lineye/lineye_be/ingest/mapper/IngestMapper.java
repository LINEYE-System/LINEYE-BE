package com.lineye.lineye_be.ingest.mapper;

import com.lineye.lineye_be.ingest.dto.*;
import com.lineye.lineye_be.spc.dto.SpcStatus;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Optional;

@Mapper
public interface IngestMapper {

    Optional<String> lockMachine(
            @Param("machineId") String machineId
    );

    Optional<ExistingRun> findRunByEventId(
            @Param("eventId") String eventId
    );

    Optional<ProductIdentity> findProduct(
            @Param("productId") String productId
    );

    boolean existsTestSession(
            @Param("testSessionId") Long testSessionId,
            @Param("machineId") String machineId
    );

    void insertProduct(
            @Param("request") TighteningRunRequest request
    );

    void insertRun(
            @Param("request") TighteningRunRequest request,
            @Param("programKey") String programKey,
            @Param("payloadHash") String payloadHash,
            @Param("spcStatus") SpcStatus spcStatus
    );

    void insertStep(
            @Param("eventId") String eventId,
            @Param("step") StepRequest step
    );

    void updateLastSeen(
            @Param("machineId") String machineId
    );
}