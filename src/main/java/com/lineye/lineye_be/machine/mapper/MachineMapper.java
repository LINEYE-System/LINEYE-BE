package com.lineye.lineye_be.machine.mapper;

import com.lineye.lineye_be.machine.dto.MachineDetailResponse;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Optional;

@Mapper
public interface MachineMapper {

    Optional<MachineDetailResponse> findDetailById(
            @Param("machineId") String machineId
    );

    int updateApiKeyHash(
            @Param("machineId") String machineId,
            @Param("apiKeyHash") String apiKeyHash
    );

    Optional<String> findIdByApiKeyHash(
        @Param("apiKeyHash") String apikeyHash
    );

    List<MachineDetailResponse> findAllMachines();
}
