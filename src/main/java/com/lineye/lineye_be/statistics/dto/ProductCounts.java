package com.lineye.lineye_be.statistics.dto;

// 제품 수(지금 상태 기준). decided = 판정이 끝난 제품(승인 + 폐기), scrapRate = scrapped / decided (없으면 null)
public record ProductCounts(long total, long waiting, long ready, long hold, long approved, long scrapped,
                            long decided, Double scrapRate) {
}