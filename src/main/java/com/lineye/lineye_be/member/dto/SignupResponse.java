package com.lineye.lineye_be.member.dto;

public record SignupResponse(String id, String loginId, String name, Role role) {

    public static SignupResponse from(Member member) {
        return new SignupResponse(String.valueOf(member.getId()), member.getLoginId(), member.getName(), member.getRole());
    }
}