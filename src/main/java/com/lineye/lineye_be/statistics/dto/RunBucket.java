package com.lineye.lineye_be.statistics.dto;

import java.time.LocalDateTime;

// 구간 하나의 작업 수 (조회 결과 그릇). start는 KST 구간 시작 시각
public record RunBucket(LocalDateTime start, long runTotal, long runNok, long spcAbnormal) {
}