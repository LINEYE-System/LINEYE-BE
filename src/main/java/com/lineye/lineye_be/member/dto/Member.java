package com.lineye.lineye_be.member.dto;

import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

@Getter
@Setter
public class Member {
    private Long id;
    private String loginId;
    private String passwordHash;
    private String name;
    private Role role;
    private boolean active;
    private OffsetDateTime createdAt;
}
