package com.lineye.lineye_be.member.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

// name·newPassword는 바꿀 때만 보낸다 (안 보내면 null → 검사하지 않음)
public record UpdateMeRequest(
        @Pattern(regexp = "^(?=.*\\S).{1,80}$", message = "이름은 공백이 아닌 1~80자입니다.")
        String name,

        @NotBlank(message = "현재 비밀번호를 입력해 주세요.")
        String currentPassword,

        @Pattern(regexp = "^[\\x21-\\x7E]{8,64}$", message = "비밀번호는 공백 없는 영문·숫자·특수문자 8~64자입니다.")
        String newPassword
) {

    public boolean changesPassword() {
        return newPassword != null;
    }
}