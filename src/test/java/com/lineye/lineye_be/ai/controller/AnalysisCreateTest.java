package com.lineye.lineye_be.ai.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.lineye.lineye_be.TestcontainersConfiguration;
import com.lineye.lineye_be.ai.dto.AiAnswer;
import com.lineye.lineye_be.ai.service.AnalysisAiClient;
import com.lineye.lineye_be.global.error.BusinessException;
import com.lineye.lineye_be.global.error.ErrorCode;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AnalysisCreateTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MemberMapper memberMapper;

    @Autowired
    private TokenService tokenService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    // 실제 GMS 대신 가짜 AI (테스트마다 답을 정해 줌)
    @MockitoBean
    private AnalysisAiClient aiClient;

    private String productionToken;
    private String qualityToken;
    private Long openIncidentId;

    // M06에 대응 건(IN_PROGRESS)과 왼쪽 작업 1건(토크 1.45), 토크 기준
    @BeforeEach
    void setUp() {
        jdbcTemplate.update("UPDATE machine SET program_key = 'S04_TEST' WHERE id = 'M06'");
        productionToken = tokenService.createAccessToken(createMember("anc01", Role.PRODUCTION));
        qualityToken = tokenService.createAccessToken(createMember("anc02", Role.QUALITY));
        openIncidentId = insertIncident("M06", "IN_PROGRESS");
        jdbcTemplate.update("""
                INSERT INTO spc_baseline (program_key, position, metric, version, sample_count, center_line,
                                          mr_mean, i_ucl, i_lcl, mr_ucl, sample_manifest)
                VALUES ('S04_TEST', 'L', 'FINAL_TORQUE', 1, 200, 1.404, 0.0075, 1.42395, 1.38405, 0.024503, 'test')""");
        jdbcTemplate.update("INSERT INTO product (id, machine_id) VALUES ('AI-NEW-1', 'M06')");
        jdbcTemplate.update("""
                        INSERT INTO tightening_run (event_id, machine_id, product_id, sequence, position, mode, program_key,
                                                    started_at, ended_at, result, final_torque_nm, final_angle_deg,
                                                    total_time_sec, spc_status, payload_hash)
                        VALUES (?, 'M06', 'AI-NEW-1', 1, 'L', 'PRODUCTION', 'S04_TEST',
                                '2026-12-18 09:00:00+09:00', '2026-12-18 09:00:01+09:00', 'OK', 1.45, 110, 1.8, 'ABNORMAL', 'test')""",
                UUID.randomUUID().toString());
    }

    @Test
    void 성공하면_AI_답과_서버가_계산한_근거를_저장하고_돌려준다() throws Exception {
        given(aiClient.ask(anyString(), contains("\"machineId\":\"M06\"")))
                .willReturn(new AiAnswer("토크가 높습니다", List.of("비트 마모"), List.of("비트 확인"), null));

        mockMvc.perform(post("/api/v1/analyses")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + productionToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"machineId":"M06","alertId":"%d","position":"L","question":"토크가 높은 이유는?"}"""
                                .formatted(openIncidentId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.alertId").value(String.valueOf(openIncidentId)))
                .andExpect(jsonPath("$.limit").value(50))
                .andExpect(jsonPath("$.summary").value("토크가 높습니다"))
                .andExpect(jsonPath("$.candidates[0]").value("비트 마모"))
                .andExpect(jsonPath("$.limitations").isEmpty())
                .andExpect(jsonPath("$.evidence[0].metric").value("FINAL_TORQUE"))
                .andExpect(jsonPath("$.evidence[0].recentMean").value(1.45))
                .andExpect(jsonPath("$.evidence[0].note").value("기준 안"))
                .andExpect(jsonPath("$.context.runCount").value(1))
                .andExpect(jsonPath("$.completedAt").isNotEmpty());

        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT status, error_code, response ->> '$.evidence[0].recentMean' AS mean FROM ai_analysis");
        assertThat(row.get("status")).isEqualTo("SUCCESS");
        assertThat(row.get("error_code")).isNull();
        assertThat(row.get("mean")).isEqualTo("1.45");
    }

    @Test
    void AI가_시간_초과면_504로_응답하고_실패로_기록한다() throws Exception {
        given(aiClient.ask(anyString(), anyString())).willThrow(new BusinessException(ErrorCode.AI_TIMEOUT));

        mockMvc.perform(post("/api/v1/analyses")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + productionToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"machineId":"M06","position":"L","limit":10,"question":"원인은?"}"""))
                .andExpect(status().isGatewayTimeout())
                .andExpect(jsonPath("$.code").value("AI_TIMEOUT"));

        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT status, error_code, response, sample_limit, completed_at FROM ai_analysis");
        assertThat(row.get("status")).isEqualTo("FAILED");
        assertThat(row.get("error_code")).isEqualTo("AI_TIMEOUT");
        assertThat(row.get("response")).isNull();
        assertThat(row.get("sample_limit")).isEqualTo(10);
        assertThat(row.get("completed_at")).isNotNull();
    }

    @Test
    void 품질_담당자_종료된_대응_건_다른_설비의_대응_건은_AI를_부르지_않고_거절한다() throws Exception {
        Long closedId = insertIncident("M06", "CLOSED");
        Long otherMachineId = insertIncident("M07", "NEW");

        request(qualityToken, "M06", openIncidentId).andExpect(status().isForbidden());
        request(productionToken, "M06", closedId)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STATE_CONFLICT"));
        request(productionToken, "M06", otherMachineId)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("alertId"));

        verifyNoInteractions(aiClient);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM ai_analysis", Long.class)).isZero();
    }

    private org.springframework.test.web.servlet.ResultActions request(String token, String machineId,
                                                                       Long alertId) throws Exception {
        return mockMvc.perform(post("/api/v1/analyses")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"machineId":"%s","alertId":"%d","position":"L","question":"원인은?"}"""
                        .formatted(machineId, alertId)));
    }

    private Long insertIncident(String machineId, String status) {
        jdbcTemplate.update("""
                INSERT INTO incident (machine_id, status, first_at, last_at)
                VALUES (?, ?, '2026-12-18 08:00:00+09:00', '2026-12-18 08:00:00+09:00')""", machineId, status);
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private Member createMember(String loginId, Role role) {
        Member member = new Member();
        member.setLoginId(loginId);
        member.setPasswordHash("hash");
        member.setName("분석요청테스트");
        memberMapper.insert(member);
        jdbcTemplate.update("UPDATE member SET role = ? WHERE id = ?", role.name(), member.getId());
        member.setRole(role);
        return member;
    }
}