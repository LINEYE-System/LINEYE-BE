package com.lineye.lineye_be.machine.service;

import com.lineye.lineye_be.global.error.BusinessException;
import com.lineye.lineye_be.global.error.ErrorCode;
import com.lineye.lineye_be.machine.dto.MachineDetailResponse;
import com.lineye.lineye_be.machine.dto.MachineListResponse;
import com.lineye.lineye_be.machine.mapper.MachineMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MachineService {

    private final MachineMapper machineMapper;

    @Transactional(readOnly = true)
    public MachineDetailResponse getDetail(String machineId) {
        return machineMapper.findDetailById(machineId)
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.NOT_FOUND,
                        "등록되지 않은 설비입니다."
                ));
    }

    @Transactional(readOnly = true)
    public MachineListResponse getMachines() {

        return new MachineListResponse(
                machineMapper.findAllMachines()
        );
    }
}
