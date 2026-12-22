package com.lineye.lineye_be.ingest.controller;

import com.lineye.lineye_be.ingest.dto.TighteningRunRequest;
import com.lineye.lineye_be.ingest.service.IngestService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/ingest")
@RequiredArgsConstructor
public class IngestController {

    private final IngestService ingestService;

    @PostMapping("/runs")
    public ResponseEntity<Void> ingest(
            @AuthenticationPrincipal String machineId,
            @Valid @RequestBody TighteningRunRequest request
    ) {

        boolean created = ingestService.ingest(
                machineId,
                request
        );

        return ResponseEntity
                .status(created ? 201 : 200)
                .build();
    }
}