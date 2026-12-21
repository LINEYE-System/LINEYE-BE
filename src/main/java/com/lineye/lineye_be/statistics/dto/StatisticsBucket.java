package com.lineye.lineye_be.statistics.dto;

// 추이(series)를 묶는 단위. sqlFormat은 MySQL DATE_FORMAT에 넣어 구간 시작 시각을 만든다
public enum StatisticsBucket {
    HOUR("%Y-%m-%d %H:00:00", 7),
    DAY("%Y-%m-%d 00:00:00", 92);

    private final String sqlFormat;
    private final int maxDays;  // 한 번에 조회할 수 있는 기간 (차트가 너무 길어지지 않게)

    StatisticsBucket(String sqlFormat, int maxDays) {
        this.sqlFormat = sqlFormat;
        this.maxDays = maxDays;
    }

    // XML에서 #{bucket.sqlFormat}으로 읽는다
    public String getSqlFormat() {
        return sqlFormat;
    }

    public int getMaxDays() {
        return maxDays;
    }
}