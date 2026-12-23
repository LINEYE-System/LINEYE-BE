package com.lineye.lineye_be.spc.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;

public record SpcChartResponse(
        Baseline baseline,
        List<Point> points,
        long evaluatedCount
) {

    public record Baseline(
            String version,
            BigDecimal cl,
            BigDecimal ucl,
            BigDecimal lcl,
            BigDecimal mrUcl,
            BigDecimal mrLcl
    ) {
        public static Baseline from(SpcBaseline baseline) {
            return new Baseline(
                    String.format(Locale.ROOT, "B%02d", baseline.version()),
                    baseline.centerLine(),
                    baseline.iUcl(),
                    baseline.iLcl(),
                    baseline.mrUcl(),
                    BigDecimal.ZERO
            );
        }
    }

    public record Point(
            String runId,
            BigDecimal value,
            BigDecimal mr,
            Boolean iSignal,
            Boolean mrSignal
    ) {
    }
}
