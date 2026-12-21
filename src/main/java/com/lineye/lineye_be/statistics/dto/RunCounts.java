package com.lineye.lineye_be.statistics.dto;

// 체결 작업 수. nokRate = nok / total (작업이 없으면 null)
public record RunCounts(long total, long ok, long nok, Double nokRate) {
}