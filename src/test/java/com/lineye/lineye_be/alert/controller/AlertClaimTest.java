package com.lineye.lineye_be.alert.controller;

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

import java.util.Map;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AlertClaimTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MemberMapper memberMapper;

    @Autowired
    private TokenService tokenService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Member producer;
    private String producerToken;
    private String otherProducerToken;
    private String qualityToken;
    private Long incidentId;

    @BeforeEach
    void setUp() {
        producer = createMember("claim01", Role.PRODUCTION);
        producerToken = tokenService.createAccessToken(producer);
        otherProducerToken = tokenService.createAccessToken(createMember("claim02", Role.PRODUCTION));
        qualityToken = tokenService.createAccessToken(createMember("claim03", Role.QUALITY));

        jdbcTemplate.update("""
                INSERT INTO incident (machine_id, status, first_at, last_at)
                VALUES ('M01', 'NEW', '2026-12-18 09:10:00+09:00', '2026-12-18 09:10:00+09:00')""");
        incidentId = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    @Test
    void 생산_담당자가_접수하면_담당자가_되고_version이_오른다() throws Exception {
        claim(producerToken, "{\"version\":0}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.incident.id").value(String.valueOf(incidentId)))
                .andExpect(jsonPath("$.incident.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.incident.assigneeId").value(String.valueOf(producer.getId())))
                .andExpect(jsonPath("$.incident.version").value(1));

        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT status, assignee_id, version FROM incident WHERE id = ?", incidentId);
        assertThat(row.get("status")).isEqualTo("IN_PROGRESS");
        assertThat(((Number) row.get("assignee_id")).longValue()).isEqualTo(producer.getId());
        assertThat(((Number) row.get("version")).intValue()).isEqualTo(1);
    }

    @Test
    void version이_다르거나_이미_접수된_건이면_409로_응답한다() throws Exception {
        // 다른 사람이 먼저 바꿔서 DB version이 1이 된 상태에서, 화면은 아직 version 0을 들고 있는 경우
        jdbcTemplate.update("UPDATE incident SET version = 1 WHERE id = ?", incidentId);
        claim(producerToken, "{\"version\":0}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("VERSION_CONFLICT"));

        // 먼저 접수된 뒤 다른 생산 담당자가 접수하는 경우
        claim(producerToken, "{\"version\":1}").andExpect(status().isOk());
        claim(otherProducerToken, "{\"version\":2}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STATE_CONFLICT"));
    }

    @Test
    void 품질_담당자가_접수하면_403으로_응답한다() throws Exception {
        claim(qualityToken, "{\"version\":0}")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        Integer version = jdbcTemplate.queryForObject("SELECT version FROM incident WHERE id = ?", Integer.class, incidentId);
        assertThat(version).isZero();
    }

    private ResultActions claim(String token, String body) throws Exception {
        return mockMvc.perform(post("/api/v1/alerts/{id}/claim", incidentId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private Member createMember(String loginId, Role role) {
        Member member = new Member();
        member.setLoginId(loginId);
        member.setPasswordHash("hash");
        member.setName("접수테스트");
        memberMapper.insert(member);
        jdbcTemplate.update("UPDATE member SET role = ? WHERE id = ?", role.name(), member.getId());
        member.setRole(role);
        return member;
    }
}