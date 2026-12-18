package com.lineye.lineye_be.member.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.lineye.lineye_be.TestcontainersConfiguration;
import com.lineye.lineye_be.member.dto.Member;
import com.lineye.lineye_be.member.dto.Role;
import com.lineye.lineye_be.member.mapper.MemberMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MemberMapper memberMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void 가입하면_201과_생산_역할로_응답한다() throws Exception {
        signup("""
                {"loginId": "newuser01", "password": "password1!", "name": "신규사용자"}
                """)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isString())
                .andExpect(jsonPath("$.loginId").value("newuser01"))
                .andExpect(jsonPath("$.name").value("신규사용자"))
                .andExpect(jsonPath("$.role").value("PRODUCTION"))
                .andExpect(jsonPath("$.password").doesNotExist());

        Member saved = memberMapper.findByLoginId("newuser01").orElseThrow();
        assertThat(saved.getPasswordHash()).startsWith("$2a$");
        assertThat(passwordEncoder.matches("password1!", saved.getPasswordHash())).isTrue();
    }

    @Test
    void 역할을_보내도_생산_담당자로_가입된다() throws Exception {
        signup("""
                {"loginId": "newuser01", "password": "password1!", "name": "신규사용자", "role": "QUALITY"}
                """)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("PRODUCTION"));

        assertThat(memberMapper.findByLoginId("newuser01").orElseThrow().getRole()).isEqualTo(Role.PRODUCTION);
    }

    @Test
    void 같은_아이디로_가입하면_409로_응답한다() throws Exception {
        String body = """
                {"loginId": "newuser01", "password": "password1!", "name": "신규사용자"}
                """;
        signup(body).andExpect(status().isCreated());

        signup(body)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STATE_CONFLICT"))
                .andExpect(jsonPath("$.message").value("이미 사용 중인 아이디입니다."));
    }

    @Test
    void 입력값이_잘못되면_400과_필드별_오류로_응답한다() throws Exception {
        signup("""
                {"loginId": "ab", "password": "short", "name": ""}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.fieldErrors[*].field")
                        .value(containsInAnyOrder("loginId", "password", "name")));
    }

    @Test
    void 값이_빠지면_입력하라는_오류로_응답한다() throws Exception {
        signup("{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[*].message")
                        .value(containsInAnyOrder("아이디를 입력해 주세요.", "비밀번호를 입력해 주세요.", "이름을 입력해 주세요.")));
    }

    private ResultActions signup(String body) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/signup")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }
}