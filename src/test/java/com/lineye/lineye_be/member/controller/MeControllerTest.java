package com.lineye.lineye_be.member.controller;

import static org.hamcrest.Matchers.endsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.lineye.lineye_be.TestcontainersConfiguration;
import com.lineye.lineye_be.member.dto.Member;
import com.lineye.lineye_be.member.dto.Role;
import com.lineye.lineye_be.member.mapper.MemberMapper;
import com.lineye.lineye_be.member.service.TokenService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MeControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MemberMapper memberMapper;

    @Autowired
    private TokenService tokenService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Member member;
    private String accessToken;

    @BeforeEach
    void setUp() {
        member = new Member();
        member.setLoginId("me01");
        member.setPasswordHash("hash");
        member.setName("내정보테스트");
        memberMapper.insert(member);

        // 가입 기본 역할과 같게 맞춰 토큰을 만든다
        member.setRole(Role.PRODUCTION);
        accessToken = tokenService.createAccessToken(member);
    }

    @Test
    void 내_정보를_조회한다() throws Exception {
        mockMvc.perform(get("/api/v1/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(String.valueOf(member.getId())))
                .andExpect(jsonPath("$.loginId").value("me01"))
                .andExpect(jsonPath("$.name").value("내정보테스트"))
                .andExpect(jsonPath("$.role").value("PRODUCTION"))
                .andExpect(jsonPath("$.createdAt").value(endsWith("+09:00")))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void 토큰이_없으면_401로_응답한다() throws Exception {
        mockMvc.perform(get("/api/v1/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void 탈퇴한_회원의_토큰이면_401로_응답한다() throws Exception {
        jdbcTemplate.update("UPDATE member SET active = false WHERE id = ?", member.getId());

        mockMvc.perform(get("/api/v1/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }
}