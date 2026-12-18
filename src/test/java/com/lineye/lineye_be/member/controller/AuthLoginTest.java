package com.lineye.lineye_be.member.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.lineye.lineye_be.TestcontainersConfiguration;
import com.lineye.lineye_be.member.dto.Member;
import com.lineye.lineye_be.member.dto.RefreshToken;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AuthLoginTest {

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
        member.setLoginId("login01");
        member.setPasswordHash(passwordEncoder.encode("password1!"));
        member.setName("로그인테스트");
        memberMapper.insert(member);
        memberId = member.getId();
    }

    @Test
    void 로그인하면_액세스_토큰과_리프레시_쿠키를_준다() throws Exception {
        MvcResult result = login("login01", "password1!")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isString())
                .andExpect(jsonPath("$.id").value(String.valueOf(memberId)))
                .andExpect(jsonPath("$.name").value("로그인테스트"))
                .andExpect(jsonPath("$.role").value("PRODUCTION"))
                .andExpect(jsonPath("$.refreshToken").doesNotExist())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("HttpOnly")))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("SameSite=Strict")))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Path=/api/v1/auth")))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Max-Age=604800")))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, not(containsString("Secure"))))
                .andReturn();

        // 쿠키의 원문은 DB에 해시로만 저장된다
        String refreshToken = result.getResponse().getCookie(AuthController.REFRESH_COOKIE).getValue();
        RefreshToken saved = refreshTokenMapper.findByTokenHash(tokenService.hash(refreshToken)).orElseThrow();
        assertThat(saved.getMemberId()).isEqualTo(memberId);

        // 액세스 토큰에는 회원 id와 역할이 들어 있다
        String accessToken = JsonPath.read(result.getResponse().getContentAsString(), "$.accessToken");
        Jwt jwt = jwtDecoder.decode(accessToken);
        assertThat(jwt.getSubject()).isEqualTo(String.valueOf(memberId));
        assertThat(jwt.getClaimAsString("role")).isEqualTo("PRODUCTION");
    }

    @Test
    void 받은_액세스_토큰으로_인증이_필요한_API를_통과한다() throws Exception {
        MvcResult result = login("login01", "password1!").andReturn();
        String accessToken = JsonPath.read(result.getResponse().getContentAsString(), "$.accessToken");

        // 아직 없는 경로: 인증을 통과하면 404
        mockMvc.perform(get("/api/v1/not-exists").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void 비밀번호가_틀리면_401로_응답한다() throws Exception {
        login("login01", "wrong-password")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
                .andExpect(jsonPath("$.message").value("아이디 또는 비밀번호가 올바르지 않습니다."))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
    }

    @Test
    void 없는_아이디면_401로_응답한다() throws Exception {
        login("nobody", "password1!")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("아이디 또는 비밀번호가 올바르지 않습니다."));
    }

    @Test
    void 비활성_계정이면_401로_응답한다() throws Exception {
        jdbcTemplate.update("UPDATE member SET active = false WHERE id = ?", memberId);

        login("login01", "password1!")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("아이디 또는 비밀번호가 올바르지 않습니다."));
    }

    @Test
    void 값이_빠지면_400으로_응답한다() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }

    private ResultActions login(String loginId, String password) throws Exception {
        String body = """
                {"loginId": "%s", "password": "%s"}
                """.formatted(loginId, password);
        return mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }
}