package com.lineye.lineye_be.member.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.OffsetDateTime;

import com.jayway.jsonpath.JsonPath;
import com.lineye.lineye_be.TestcontainersConfiguration;
import com.lineye.lineye_be.member.dto.Member;
import com.lineye.lineye_be.member.dto.RefreshToken;
import com.lineye.lineye_be.member.mapper.MemberMapper;
import com.lineye.lineye_be.member.mapper.RefreshTokenMapper;
import com.lineye.lineye_be.member.service.TokenService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AuthRefreshLogoutTest {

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

    @Autowired
    private JwtDecoder jwtDecoder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Long memberId;

    @BeforeEach
    void setUp() {
        Member member = new Member();
        member.setLoginId("refresh01");
        member.setPasswordHash(passwordEncoder.encode("password1!"));
        member.setName("재발급테스트");
        memberMapper.insert(member);
        memberId = member.getId();
    }

    @Test
    void 재발급하면_새_액세스_토큰과_새_리프레시_쿠키를_준다() throws Exception {
        String oldToken = loginAndGetRefreshToken();

        MvcResult result = refresh(oldToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isString())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("HttpOnly")))
                .andReturn();

        String newToken = result.getResponse().getCookie(AuthController.REFRESH_COOKIE).getValue();
        assertThat(newToken).isNotEqualTo(oldToken);
        assertThat(refreshTokenMapper.findByTokenHash(tokenService.hash(oldToken))).isEmpty();
        assertThat(refreshTokenMapper.findByTokenHash(tokenService.hash(newToken))).isPresent();
    }

    @Test
    void 한_번_쓴_리프레시_토큰은_다시_쓸_수_없다() throws Exception {
        String oldToken = loginAndGetRefreshToken();
        refresh(oldToken).andExpect(status().isOk());

        refresh(oldToken)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void 쿠키가_없으면_401로_응답한다() throws Exception {
        mockMvc.perform(post("/api/v1/auth/refresh"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void 만료된_리프레시_토큰이면_401로_응답한다() throws Exception {
        String expiredToken = tokenService.createRefreshToken();
        RefreshToken saved = new RefreshToken();
        saved.setMemberId(memberId);
        saved.setTokenHash(tokenService.hash(expiredToken));
        saved.setExpiresAt(OffsetDateTime.now().minusMinutes(1));
        refreshTokenMapper.insert(saved);

        refresh(expiredToken).andExpect(status().isUnauthorized());
    }

    @Test
    void 비활성_회원이면_401로_응답한다() throws Exception {
        String token = loginAndGetRefreshToken();
        jdbcTemplate.update("UPDATE member SET active = false WHERE id = ?", memberId);

        refresh(token).andExpect(status().isUnauthorized());
    }

    @Test
    void 역할은_DB의_최신_값으로_다시_넣는다() throws Exception {
        String token = loginAndGetRefreshToken();
        jdbcTemplate.update("UPDATE member SET role = 'QUALITY' WHERE id = ?", memberId);

        MvcResult result = refresh(token).andExpect(status().isOk()).andReturn();

        String accessToken = JsonPath.read(result.getResponse().getContentAsString(), "$.accessToken");
        assertThat(jwtDecoder.decode(accessToken).getClaimAsString("role")).isEqualTo("QUALITY");
    }

    @Test
    void 만료된_액세스_토큰이_헤더에_붙어_와도_재발급할_수_있다() throws Exception {
        String token = loginAndGetRefreshToken();

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(new Cookie(AuthController.REFRESH_COOKIE, token))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer expired.or.invalid"))
                .andExpect(status().isOk());
    }

    @Test
    void 로그아웃하면_토큰을_지우고_쿠키를_삭제한다() throws Exception {
        String token = loginAndGetRefreshToken();

        mockMvc.perform(post("/api/v1/auth/logout").cookie(new Cookie(AuthController.REFRESH_COOKIE, token)))
                .andExpect(status().isNoContent())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Max-Age=0")))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Path=/api/v1/auth")));

        assertThat(refreshTokenMapper.findByTokenHash(tokenService.hash(token))).isEmpty();
        refresh(token).andExpect(status().isUnauthorized());
    }

    @Test
    void 쿠키_없이_로그아웃해도_204로_응답한다() throws Exception {
        mockMvc.perform(post("/api/v1/auth/logout"))
                .andExpect(status().isNoContent());
    }

    private String loginAndGetRefreshToken() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"loginId": "refresh01", "password": "password1!"}
                                """))
                .andExpect(status().isOk())
                .andReturn();
        return result.getResponse().getCookie(AuthController.REFRESH_COOKIE).getValue();
    }

    private ResultActions refresh(String refreshToken) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/refresh")
                .cookie(new Cookie(AuthController.REFRESH_COOKIE, refreshToken)));
    }
}