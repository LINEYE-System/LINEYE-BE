package com.lineye.lineye_be.alert.dto;

import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

// 경보가 난 체결 작업 요약 (tightening_run 테이블)
@Getter
@Setter
public class RunSummary {
    private String runId;
    private String productId;
    private String position;
    private OffsetDateTime endedAt;
    private String result;
    private String spcStatus;
}