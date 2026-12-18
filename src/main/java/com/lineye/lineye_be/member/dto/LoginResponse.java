package com.lineye.lineye_be.member.dto;

public record LoginResponse(String accessToken, String id, String name, Role role) {

    public static LoginResponse from(IssuedTokens tokens) {
        Member member = tokens.member();
        return new LoginResponse(tokens.accessToken(), String.valueOf(member.getId()), member.getName(), member.getRole());
    }
}