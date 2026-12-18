package com.lineye.lineye_be.global.error;

import java.util.List;

public record ErrorResponse(String code, String message, List<FieldErrorDetail> fieldErrors) {

    public record FieldErrorDetail(String field, String message) {

    }

    public static ErrorResponse of(ErrorCode code, String message) {
        return new ErrorResponse(code.name(), message, List.of());
    }

    public static ErrorResponse of(ErrorCode code, String message, List<FieldErrorDetail> fieldErrors) {
        return new ErrorResponse(code.name(), message, fieldErrors);
    }
}