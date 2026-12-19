package com.lineye.lineye_be.global.response;

import java.util.List;

public record ListResponse<T>(List<T> items, long total) {
}