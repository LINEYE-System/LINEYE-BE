package com.lineye.lineye_be.member.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
class MeDeleteTest {

    private static final String REFRESH_HASH = "b".repeat(64);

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
        member.setLoginId("delete01");
        member.setPasswordHash(passwordEncoder.encode("password1!"));
        member.setName("탈퇴테스트");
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
    void 탈퇴하면_비활성화되고_리프레시_토큰과_쿠키를_지운다() throws Exception {
        deleteMe("password1!")
                .andExpect(status().isNoContent())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Max-Age=0")))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Path=/api/v1/auth")));

        Member saved = memberMapper.findById(memberId).orElseThrow();
        assertThat(saved.isActive()).isFalse();
        assertThat(saved.getLoginId()).isEqualTo("delete01");
        assertThat(refreshTokenMapper.findByTokenHash(REFRESH_HASH)).isEmpty();
    }

    @Test
    void 탈퇴하면_로그인과_내_정보_조회가_막힌다() throws Exception {
        deleteMe("password1!").andExpect(status().isNoContent());

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"loginId": "delete01", "password": "password1!"}
                                """))
                .andExpect(status().isUnauthorized());

        // 아직 만료되지 않은 액세스 토큰이어도 401
        mockMvc.perform(get("/api/v1/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void 탈퇴한_아이디로는_다시_가입할_수_없다() throws Exception {
        deleteMe("password1!").andExpect(status().isNoContent());

        mockMvc.perform(post("/api/v1/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"loginId": "delete01", "password": "password1!", "name": "다시가입"}
                                """))
                .andExpect(status().isConflict());
    }

    @Test
    void 현재_비밀번호가_틀리면_400이고_탈퇴되지_않는다() throws Exception {
        deleteMe("wrong-password")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("currentPassword"))
                .andExpect(jsonPath("$.fieldErrors[0].message").value("현재 비밀번호가 올바르지 않습니다."));

        assertThat(memberMapper.findById(memberId).orElseThrow().isActive()).isTrue();
        assertThat(refreshTokenMapper.findByTokenHash(REFRESH_HASH)).isPresent();
    }

    @Test
    void 현재_비밀번호를_보내지_않으면_400으로_응답한다() throws Exception {
        mockMvc.perform(delete("/api/v1/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("currentPassword"))
                .andExpect(jsonPath("$.fieldErrors[0].message").value("현재 비밀번호를 입력해 주세요."));
    }

    private ResultActions deleteMe(String currentPassword) throws Exception {
        return mockMvc.perform(delete("/api/v1/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"currentPassword": "%s"}
                        """.formatted(currentPassword)));
    }
}