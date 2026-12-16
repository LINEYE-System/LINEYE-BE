package com.lineye.lineye_be.global.error;

import java.util.List;

public record ErrorResponse(String code, String message, List<FieldErrorDetail> errors) {

    public record FieldErrorDetail(String field, String reason) {

    }

    public static ErrorResponse of(ErrorCode code, String message) {
        return new ErrorResponse(code.name(), message, List.of());
    }

    public static ErrorResponse of(ErrorCode code, String message, List<FieldErrorDetail> errors) {
        return new ErrorResponse(code.name(), message, errors);
    }
}
