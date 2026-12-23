package com.lineye.lineye_be.machine.mapper;

import com.lineye.lineye_be.machine.dto.*;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

@Mapper
public interface MachineCommandMapper {

    Optional<MachineControlState> lockMachine(
            @Param("machineId") String machineId
    );

    void insertCommand(MachineCommand command);

    boolean existsPendingCommand(@Param("machineId") String machineId);

    List<PendingCommand> findPendingCommands(
            @Param("machineId") String machineId
    );

    Optional<MachineCommand> findCommandForUpdate(
            @Param("commandId") Long commandId
    );

    int completeCommand(
            @Param("commandId") Long commandId,
            @Param("ack") CommandAckRequest ack,
            @Param("ackHash") String ackHash
    );

    int updateMachineState(
            @Param("machineId") String machineId,
            @Param("reportedState") String reportedState,
            @Param("reportedAt") OffsetDateTime reportedAt
    );

    void updateLastSeen(
            @Param("machineId") String machineId
    );

    Optional<CommandDetailResponse> findCommandDetail(
            @Param("machineId") String machineId,
            @Param("commandId") Long commandId
    );
}
