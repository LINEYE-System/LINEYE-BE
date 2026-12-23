package com.lineye.lineye_be.spc.dto;

import java.math.BigDecimal;

public record PreviousSpcValue(
        SpcMetric metric,
        Long baselineId,
        BigDecimal value
) {
}
