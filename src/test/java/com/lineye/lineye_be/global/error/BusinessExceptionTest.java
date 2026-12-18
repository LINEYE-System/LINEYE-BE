package com.lineye.lineye_be.global.error;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class BusinessExceptionTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void 필드_오류를_담은_업무_오류는_400과_fieldErrors로_응답한다() {
        var response = handler.handleBusiness(
                BusinessException.invalidField("currentPassword", "현재 비밀번호가 올바르지 않습니다."));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().code()).isEqualTo("INVALID_INPUT");
        assertThat(response.getBody().fieldErrors())
                .containsExactly(new ErrorResponse.FieldErrorDetail("currentPassword", "현재 비밀번호가 올바르지 않습니다."));
    }

    @Test
    void 필드_오류가_없는_업무_오류는_빈_fieldErrors로_응답한다() {
        var response = handler.handleBusiness(new BusinessException(ErrorCode.STATE_CONFLICT));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody().message()).isEqualTo("현재 상태에서는 처리할 수 없습니다.");
        assertThat(response.getBody().fieldErrors()).isEmpty();
    }
}