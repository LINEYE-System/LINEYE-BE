package com.lineye.lineye_be.report.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ResponseCreateTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MemberMapper memberMapper;

    @Autowired
    private TokenService tokenService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Member assignee;
    private String assigneeToken;
    private String otherProducerToken;
    private String qualityToken;
    private Long incidentId;

    @BeforeEach
    void setUp() {
        assignee = createMember("resp01", Role.PRODUCTION);
        assigneeToken = tokenService.createAccessToken(assignee);
        otherProducerToken = tokenService.createAccessToken(createMember("resp02", Role.PRODUCTION));
        qualityToken = tokenService.createAccessToken(createMember("resp03", Role.QUALITY));

        // 담당자가 접수한(IN_PROGRESS) 대응 건
        jdbcTemplate.update("""
                        INSERT INTO incident (machine_id, status, assignee_id, first_at, last_at, version)
                        VALUES ('M01', 'IN_PROGRESS', ?, '2026-12-18 09:10:00+09:00', '2026-12-18 09:10:00+09:00', 1)""",
                assignee.getId());
        incidentId = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    @Test
    void 담당자가_작성하면_DRAFT_version_0으로_저장된다() throws Exception {
        create(assigneeToken, body())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.alertId").value(String.valueOf(incidentId)))
                .andExpect(jsonPath("$.machineId").value("M01"))
                .andExpect(jsonPath("$.title").value("체결 시간 이상"))
                .andExpect(jsonPath("$.cause").value("속도 설정 변화 의심"))
                .andExpect(jsonPath("$.analysisId").isEmpty())
                .andExpect(jsonPath("$.authorId").value(String.valueOf(assignee.getId())))
                .andExpect(jsonPath("$.authorName").value("조치테스트"))
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.version").value(0));

        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM response_record WHERE incident_id = ? AND status = 'DRAFT'", Integer.class, incidentId);
        assertThat(count).isEqualTo(1);
    }

    @Test
    void 이미_기록이_있거나_처리_중이_아닌_대응_건이면_409로_응답한다() throws Exception {
        create(assigneeToken, body()).andExpect(status().isCreated());
        create(assigneeToken, body())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STATE_CONFLICT"));

        // 제출되어 SUBMITTED가 된 대응 건
        jdbcTemplate.update("DELETE FROM response_record WHERE incident_id = ?", incidentId);
        jdbcTemplate.update("UPDATE incident SET status = 'SUBMITTED' WHERE id = ?", incidentId);
        create(assigneeToken, body())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STATE_CONFLICT"));
    }

    @Test
    void 담당자가_아니거나_품질_담당자면_403으로_응답한다() throws Exception {
        create(otherProducerToken, body())
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        create(qualityToken, body())
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM response_record WHERE incident_id = ?", Integer.class, incidentId);
        assertThat(count).isZero();
    }

    private String body() {
        return """
                {"alertId":"%d","title":"체결 시간 이상","inspectionNote":"설정 비교",
                 "cause":"속도 설정 변화 의심","actionNote":"외부 조치 결과 기록"}""".formatted(incidentId);
    }

    private ResultActions create(String token, String body) throws Exception {
        return mockMvc.perform(post("/api/v1/responses")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private Member createMember(String loginId, Role role) {
        Member member = new Member();
        member.setLoginId(loginId);
        member.setPasswordHash("hash");
        member.setName("조치테스트");
        memberMapper.insert(member);
        jdbcTemplate.update("UPDATE member SET role = ? WHERE id = ?", role.name(), member.getId());
        member.setRole(role);
        return member;
    }
}