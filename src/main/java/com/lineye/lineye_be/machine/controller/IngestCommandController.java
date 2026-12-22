package com.lineye.lineye_be.machine.controller;

import com.lineye.lineye_be.machine.dto.CommandAckRequest;
import com.lineye.lineye_be.machine.dto.PendingCommandsResponse;
import com.lineye.lineye_be.machine.service.MachineCommandService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/ingest")
@RequiredArgsConstructor
public class IngestCommandController {

    private final MachineCommandService commandService;

    @GetMapping("/commands")
    public PendingCommandsResponse getCommands(
            @AuthenticationPrincipal String authenticatedMachineId,
            @RequestParam String machineId
    ) {

        return new PendingCommandsResponse(
                commandService.getCommands(
                        authenticatedMachineId,
                        machineId
                )
        );
    }

    @PostMapping("/commands/{id}/ack")
    public ResponseEntity<Void> acknowledge(
            @AuthenticationPrincipal String authenticatedMachineId,
            @PathVariable("id") Long commandId,
            @Valid @RequestBody CommandAckRequest request
    ) {

        commandService.acknowledge(
                authenticatedMachineId,
                commandId,
                request
        );

        return ResponseEntity.ok().build();
    }
}