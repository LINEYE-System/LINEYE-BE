package com.lineye.lineye_be.ai.controller;

import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.nullValue;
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
class AnalysisQueryTest {

    private static final String RESPONSE = """
            {"summary":"토크가 높습니다","candidates":["비트 마모"],"checks":["비트 확인"],
             "evidence":[{"metric":"FINAL_TORQUE","baselineMean":1.404,"recentMean":1.426,"note":"상한 초과 1건"}],
             "limitations":["표본이 적음"]}""";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MemberMapper memberMapper;

    @Autowired
    private TokenService tokenService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Member requester;
    private String qualityToken;
    private Long incidentId;
    private Long successId;
    private Long failedId;
    private Long otherMachineId;

    // M02 대응 건에 성공 1·실패 1, 대응 건 없이 M01 성공 1
    @BeforeEach
    void setUp() {
        requester = createMember("ana01", Role.PRODUCTION);
        qualityToken = tokenService.createAccessToken(createMember("ana02", Role.QUALITY));
        jdbcTemplate.update("""
                        INSERT INTO incident (machine_id, status, assignee_id, first_at, last_at, version)
                        VALUES ('M02', 'IN_PROGRESS', ?, '2026-12-18 08:00:00+09:00', '2026-12-18 08:00:00+09:00', 1)""",
                requester.getId());
        incidentId = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        successId = insertAnalysis("M02", incidentId, "SUCCESS", RESPONSE, null, "2026-12-18 10:00:00+09:00");
        failedId = insertAnalysis("M02", incidentId, "FAILED", null, "AI_TIMEOUT", "2026-12-18 11:00:00+09:00");
        otherMachineId = insertAnalysis("M01", null, "SUCCESS", RESPONSE, null, "2026-12-17 09:00:00+09:00");
    }

    @Test
    void 상세는_AI_답과_보낸_근거를_펼쳐서_보여주고_실패면_오류_코드만_있다() throws Exception {
        mockMvc.perform(get("/api/v1/analyses/{id}", successId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + qualityToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(String.valueOf(successId)))
                .andExpect(jsonPath("$.alertId").value(String.valueOf(incidentId)))
                .andExpect(jsonPath("$.position").value("R"))
                .andExpect(jsonPath("$.limit").value(50))
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.summary").value("토크가 높습니다"))
                .andExpect(jsonPath("$.candidates[0]").value("비트 마모"))
                .andExpect(jsonPath("$.evidence[0].baselineMean").value(1.404))
                .andExpect(jsonPath("$.requesterName").value("분석테스트"))
                .andExpect(jsonPath("$.context.machineId").value("M02"));

        mockMvc.perform(get("/api/v1/analyses/{id}", failedId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + qualityToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.errorCode").value("AI_TIMEOUT"))
                .andExpect(jsonPath("$.summary").value(nullValue()))
                .andExpect(jsonPath("$.candidates", empty()));
    }

    @Test
    void 목록은_최신순이고_설비와_대응_건으로_거르며_없는_분석은_404다() throws Exception {
        mockMvc.perform(get("/api/v1/analyses")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + qualityToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items[0].id").value(String.valueOf(failedId)))
                .andExpect(jsonPath("$.items[0].summary").value(nullValue()))
                .andExpect(jsonPath("$.items[1].summary").value("토크가 높습니다"))
                .andExpect(jsonPath("$.items[2].id").value(String.valueOf(otherMachineId)))
                .andExpect(jsonPath("$.items[2].alertId").value(nullValue()));

        mockMvc.perform(get("/api/v1/analyses").param("machineId", "M01")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + qualityToken))
                .andExpect(jsonPath("$.total").value(1));

        mockMvc.perform(get("/api/v1/analyses").param("alertId", String.valueOf(incidentId))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + qualityToken))
                .andExpect(jsonPath("$.total").value(2));

        mockMvc.perform(get("/api/v1/analyses/{id}", 999999)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + qualityToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("AI 분석을 찾을 수 없습니다."));
    }

    private Long insertAnalysis(String machineId, Long incidentId, String status, String response,
                                String errorCode, String createdAt) {
        jdbcTemplate.update("""
                        INSERT INTO ai_analysis (machine_id, incident_id, requester_id, position, sample_limit, question,
                                                 context_snapshot, status, response, error_code, created_at)
                        VALUES (?, ?, ?, 'R', 50, '원인은?', JSON_OBJECT('machineId', ?), ?, ?, ?, ?)""",
                machineId, incidentId, requester.getId(), machineId, status, response, errorCode, createdAt);
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private Member createMember(String loginId, Role role) {
        Member member = new Member();
        member.setLoginId(loginId);
        member.setPasswordHash("hash");
        member.setName("분석테스트");
        memberMapper.insert(member);
        jdbcTemplate.update("UPDATE member SET role = ? WHERE id = ?", role.name(), member.getId());
        member.setRole(role);
        return member;
    }
}