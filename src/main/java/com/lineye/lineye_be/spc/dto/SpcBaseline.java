package com.lineye.lineye_be.spc.dto;

import java.math.BigDecimal;

public record SpcBaseline(
        Long id,
        SpcMetric metric,
        int version,
        BigDecimal centerLine,
        BigDecimal iLcl,
        BigDecimal iUcl,
        BigDecimal mrUcl
) {
}
