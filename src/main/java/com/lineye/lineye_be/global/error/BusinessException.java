package com.lineye.lineye_be.global.error;

import java.util.List;

public class BusinessException extends RuntimeException {

    private final ErrorCode errorCode;
    private final List<ErrorResponse.FieldErrorDetail> fieldErrors;

    public BusinessException(ErrorCode errorCode) {
        this(errorCode, errorCode.defaultMessage());
    }

    public BusinessException(ErrorCode errorCode, String message) {
        this(errorCode, message, List.of());
    }

    public BusinessException(ErrorCode errorCode, String message, List<ErrorResponse.FieldErrorDetail> fieldErrors) {
        super(message);
        this.errorCode = errorCode;
        this.fieldErrors = List.copyOf(fieldErrors);
    }

    // 입력 칸 하나가 업무 규칙에 맞지 않을 때 (예: 현재 비밀번호 불일치) 400과 함께 그 칸을 알려 준다
    public static BusinessException invalidField(String field, String message) {
        return new BusinessException(ErrorCode.INVALID_INPUT, ErrorCode.INVALID_INPUT.defaultMessage(),
                List.of(new ErrorResponse.FieldErrorDetail(field, message)));
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }

    public List<ErrorResponse.FieldErrorDetail> getFieldErrors() {
        return fieldErrors;
    }
}