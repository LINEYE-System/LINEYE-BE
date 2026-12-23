package com.lineye.lineye_be.machine.dto;

import java.math.BigDecimal;

public record TestMeasurementAverages(BigDecimal finalTorqueNm, BigDecimal finalAngleDeg, BigDecimal totalTimeSec) {
    public static TestMeasurementAverages empty() {
        return new TestMeasurementAverages(null, null, null);
    }
}
