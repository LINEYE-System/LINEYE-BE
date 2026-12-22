package com.lineye.lineye_be.tightening.dto;

import java.util.List;

public record RunListResponse(List<RunResponse> items, int page, int size, long total) {
}
