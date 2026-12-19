package com.lineye.lineye_be.alert.dto;

import jakarta.validation.constraints.NotNull;

public record ClaimRequest(@NotNull(message = "version을 입력해 주세요.") Integer version) {
}