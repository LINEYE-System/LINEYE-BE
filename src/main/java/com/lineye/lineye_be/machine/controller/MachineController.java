package com.lineye.lineye_be.machine.controller;

import com.lineye.lineye_be.machine.dto.MachineDetailResponse;
import com.lineye.lineye_be.machine.dto.MachineListResponse;
import com.lineye.lineye_be.machine.service.MachineService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/machines")
@RequiredArgsConstructor
public class MachineController {

    private final MachineService machineService;

    @GetMapping("/{id}")
    public MachineDetailResponse getDetail(@PathVariable("id") String machineId) {
        return machineService.getDetail(machineId);
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('PRODUCTION', 'QUALITY')")
    public MachineListResponse getMachines() {

        return machineService.getMachines();
    }
}
