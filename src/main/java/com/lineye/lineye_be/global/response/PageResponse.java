package com.lineye.lineye_be.global.response;

import java.util.List;

public record PageResponse<T>(List<T> items, long total) {

    public static <T> PageResponse<T> of(List<T> items, long total) {
        return new PageResponse<>(items, total);
    }
}