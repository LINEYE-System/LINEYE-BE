package com.lineye.lineye_be.alert.controller;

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
class AlertListTest {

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
    private Long newIncidentId;

    @BeforeEach
    void setUp() {
        member = new Member();
        member.setLoginId("alert01");
        member.setPasswordHash("hash");
        member.setName("경보테스트");
        memberMapper.insert(member);
        member.setRole(Role.PRODUCTION);
        accessToken = tokenService.createAccessToken(member);

        // M01: 미접수 대응 건(NOK + SPC 경보 2개), M02: 접수된 대응 건(SPC 경보 1개)
        newIncidentId = insertIncident("M01", "NEW", null, "2026-12-18 09:10:00+09:00", "2026-12-18 09:25:00+09:00");
        insertAlert(newIncidentId, "M01", "T-P1", 1, "NOK", "2026-12-18 09:10:00+09:00");
        insertAlert(newIncidentId, "M01", "T-P2", 2, "SPC", "2026-12-18 09:25:00+09:00");
        Long claimed = insertIncident("M02", "IN_PROGRESS", member.getId(), "2026-12-18 10:00:00+09:00", "2026-12-18 10:00:00+09:00");
        insertAlert(claimed, "M02", "T-P3", 1, "SPC", "2026-12-18 10:00:00+09:00");
    }

    @Test
    void 조건에_맞는_대응_건을_최근_경보순으로_조회한다() throws Exception {
        mockMvc.perform(get("/api/v1/alerts").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.items[0].machineId").value("M02"))
                .andExpect(jsonPath("$.items[0].assigneeName").value("경보테스트"));

        mockMvc.perform(get("/api/v1/alerts")
                        .param("status", "NEW")
                        .param("type", "NOK")
                        .param("from", "2026-12-18T09:00:00+09:00")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value(String.valueOf(newIncidentId)))
                .andExpect(jsonPath("$.items[0].alertCount").value(2))
                .andExpect(jsonPath("$.items[0].alertTypes[0]").value("NOK"))
                .andExpect(jsonPath("$.items[0].alertTypes[1]").value("SPC"))
                .andExpect(jsonPath("$.items[0].assigneeId").doesNotExist())
                .andExpect(jsonPath("$.items[0].lastAt").value("2026-12-18T09:25:00+09:00"));
    }

    @Test
    void 없는_유형으로_검색하면_400으로_응답한다() throws Exception {
        mockMvc.perform(get("/api/v1/alerts")
                        .param("type", "WRONG")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("type"))
                .andExpect(jsonPath("$.fieldErrors[0].message").value("형식이 올바르지 않습니다."));
    }

    private Long insertIncident(String machineId, String status, Long assigneeId, String firstAt, String lastAt) {
        jdbcTemplate.update("""
                INSERT INTO incident (machine_id, status, assignee_id, first_at, last_at)
                VALUES (?, ?, ?, ?, ?)""", machineId, status, assigneeId, firstAt, lastAt);
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    // 경보 하나에 필요한 제품과 체결 작업도 같이 넣는다
    private void insertAlert(Long incidentId, String machineId, String productId, long sequence, String type, String at) {
        jdbcTemplate.update("INSERT INTO product (id, machine_id) VALUES (?, ?)", productId, machineId);
        String runId = java.util.UUID.randomUUID().toString();
        jdbcTemplate.update("""
                        INSERT INTO tightening_run (event_id, machine_id, product_id, sequence, position, mode, program_key,
                                                    started_at, ended_at, result, spc_status, payload_hash)
                        VALUES (?, ?, ?, ?, 'L', 'PRODUCTION', 'S04_STANDARD', ?, ?, 'OK', 'NORMAL', 'test')""",
                runId, machineId, productId, sequence, at, at);
        jdbcTemplate.update("INSERT INTO alert (incident_id, run_id, type, occurred_at) VALUES (?, ?, ?, ?)",
                incidentId, runId, type, at);
    }
}