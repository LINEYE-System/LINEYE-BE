package com.lineye.lineye_be.machine.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Optional;

@Mapper
public interface MachineMapper {

    int updateApiKeyHash(
            @Param("machineId") String machineId,
            @Param("apiKeyHash") String apiKeyHash
    );

    Optional<String> findIdByApiKeyHash(
        @Param("apiKeyHash") String apikeyHash
    );
}
