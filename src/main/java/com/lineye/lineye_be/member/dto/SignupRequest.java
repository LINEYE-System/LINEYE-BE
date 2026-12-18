package com.lineye.lineye_be.member.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record SignupRequest(
        @NotNull(message = "아이디를 입력해 주세요.")
        @Pattern(regexp = "^[A-Za-z0-9._-]{4,60}$", message = "아이디는 영문·숫자·._- 4~60자입니다.")
        String loginId,

        @NotNull(message = "비밀번호를 입력해 주세요.")
        @Pattern(regexp = "^[\\x21-\\x7E]{8,64}$", message = "비밀번호는 공백 없는 영문·숫자·특수문자 8~64자입니다.")
        String password,

        @NotBlank(message = "이름을 입력해 주세요.")
        @Size(max = 80, message = "이름은 80자 이하입니다.")
        String name
) {
}