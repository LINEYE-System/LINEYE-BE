package com.lineye.lineye_be.machine.controller;

import com.lineye.lineye_be.machine.dto.CommandDetailResponse;
import com.lineye.lineye_be.machine.dto.CommandRequest;
import com.lineye.lineye_be.machine.dto.CommandResponse;
import com.lineye.lineye_be.machine.service.MachineCommandService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/machines")
@RequiredArgsConstructor
public class MachineCommandController {

    private final MachineCommandService commandService;

    @PostMapping("/{id}/commands")
    @PreAuthorize("hasRole('QUALITY')")
    public ResponseEntity<CommandResponse> createCommand(
            @PathVariable("id") String machineId,
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CommandRequest request
    ) {

        CommandResponse response = commandService.createCommand(
                machineId,
                Long.valueOf(jwt.getSubject()),
                request
        );

        return ResponseEntity
                .accepted()
                .body(response);
    }

    @GetMapping("/{id}/commands/{commandId}")
    @PreAuthorize("hasAnyRole('PRODUCTION', 'QUALITY')")
    public CommandDetailResponse getCommandDetail(
            @PathVariable("id") String machineId,
            @PathVariable("commandId") Long commandId
    ) {

        return commandService.getCommandDetail(
                machineId,
                commandId
        );
    }
}