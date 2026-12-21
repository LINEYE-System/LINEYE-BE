package com.lineye.lineye_be.product.dto;

import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

// 제품의 체결 작업 한 건 (좌 또는 우). 최종 단계에 도달하지 못했으면 측정값이 null
@Getter
@Setter
public class ProductRun {
    private String runId;
    private String position;
    private OffsetDateTime endedAt;
    private String result;
    private String spcStatus;
    private Double finalTorqueNm;
    private Double finalAngleDeg;
    private Double totalTimeSec;
}