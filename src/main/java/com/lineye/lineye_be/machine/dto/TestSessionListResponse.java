package com.lineye.lineye_be.machine.dto;

import java.util.List;

public record TestSessionListResponse(List<TestSessionListItem> items, int page, int size, long total) {
}
