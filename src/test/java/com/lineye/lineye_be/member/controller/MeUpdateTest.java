package com.lineye.lineye_be.member.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.OffsetDateTime;

import com.lineye.lineye_be.TestcontainersConfiguration;
import com.lineye.lineye_be.member.dto.Member;
import com.lineye.lineye_be.member.dto.RefreshToken;
import com.lineye.lineye_be.member.dto.Role;
import com.lineye.lineye_be.member.mapper.MemberMapper;
import com.lineye.lineye_be.member.mapper.RefreshTokenMapper;
import com.lineye.lineye_be.member.service.TokenService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MeUpdateTest {

    private static final String REFRESH_HASH = "a".repeat(64);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MemberMapper memberMapper;

    @Autowired
    private RefreshTokenMapper refreshTokenMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private TokenService tokenService;

    private Long memberId;
    private String accessToken;

    @BeforeEach
    void setUp() {
        Member member = new Member();
        member.setLoginId("update01");
        member.setPasswordHash(passwordEncoder.encode("password1!"));
        member.setName("수정전이름");
        memberMapper.insert(member);
        memberId = member.getId();

        member.setRole(Role.PRODUCTION);
        accessToken = tokenService.createAccessToken(member);

        // 다른 기기에서 로그인해 둔 상태 (리프레시 토큰 1개)
        RefreshToken token = new RefreshToken();
        token.setMemberId(memberId);
        token.setTokenHash(REFRESH_HASH);
        token.setExpiresAt(OffsetDateTime.now().plusDays(7));
        refreshTokenMapper.insert(token);
    }

    @Test
    void 이름만_바꾸면_로그인은_유지된다() throws Exception {
        update("""
                {"name": "새이름", "currentPassword": "password1!"}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("새이름"))
                .andExpect(jsonPath("$.loginId").value("update01"))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));

        assertThat(refreshTokenMapper.findByTokenHash(REFRESH_HASH)).isPresent();
    }

    @Test
    void 비밀번호를_바꾸면_모든_리프레시_토큰과_쿠키를_지운다() throws Exception {
        update("""
                {"currentPassword": "password1!", "newPassword": "newpass12!"}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("수정전이름"))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Max-Age=0")))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Path=/api/v1/auth")));

        assertThat(refreshTokenMapper.findByTokenHash(REFRESH_HASH)).isEmpty();
        login("newpass12!").andExpect(status().isOk());
        login("password1!").andExpect(status().isUnauthorized());
    }

    @Test
    void 현재_비밀번호가_틀리면_400과_필드_오류로_응답한다() throws Exception {
        update("""
                {"name": "새이름", "currentPassword": "wrong-password"}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("currentPassword"))
                .andExpect(jsonPath("$.fieldErrors[0].message").value("현재 비밀번호가 올바르지 않습니다."));

        assertThat(memberMapper.findById(memberId).orElseThrow().getName()).isEqualTo("수정전이름");
    }

    @Test
    void 바꿀_내용이_없으면_400으로_응답한다() throws Exception {
        update("""
                {"currentPassword": "password1!"}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.message").value("바꿀 내용이 없습니다."));
    }

    @Test
    void 입력값_형식이_틀리면_400과_필드_오류로_응답한다() throws Exception {
        update("""
                {"name": "   ", "newPassword": "short"}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.length()").value(3));
    }

    @Test
    void 역할을_보내도_바뀌지_않는다() throws Exception {
        update("""
                {"name": "새이름", "currentPassword": "password1!", "role": "QUALITY"}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("PRODUCTION"));

        assertThat(memberMapper.findById(memberId).orElseThrow().getRole()).isEqualTo(Role.PRODUCTION);
    }

    private ResultActions update(String body) throws Exception {
        return mockMvc.perform(patch("/api/v1/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private ResultActions login(String password) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"loginId": "update01", "password": "%s"}
                        """.formatted(password)));
    }
}