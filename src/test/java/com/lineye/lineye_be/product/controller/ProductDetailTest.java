package com.lineye.lineye_be.product.controller;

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
class ProductDetailTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MemberMapper memberMapper;

    @Autowired
    private TokenService tokenService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Member quality;
    private String token;

    @BeforeEach
    void setUp() {
        quality = new Member();
        quality.setLoginId("pdetail01");
        quality.setPasswordHash("hash");
        quality.setName("검사담당");
        memberMapper.insert(quality);
        quality.setRole(Role.QUALITY);
        token = tokenService.createAccessToken(quality);
    }

    @Test
    void 제품_상세에_좌우_작업_경보_검사_품질_이벤트가_시간순으로_보인다() throws Exception {
        // 제품 DT-1(M01, HOLD): 왼쪽 NOK → 경보·자동 보류 → 검사 FAIL
        jdbcTemplate.update("""
                INSERT INTO product (id, machine_id, status, created_at, version)
                VALUES ('DT-1', 'M01', 'HOLD', '2026-12-18 10:00:00+09:00', 1)""");
        jdbcTemplate.update("""
                INSERT INTO tightening_run (event_id, machine_id, product_id, sequence, position, mode, program_key,
                                            started_at, ended_at, result, final_torque_nm, final_angle_deg,
                                            total_time_sec, spc_status, payload_hash)
                VALUES ('d0000000-0000-4000-8000-000000000002', 'M01', 'DT-1', 2, 'R', 'PRODUCTION', 'S04_STANDARD',
                        '2026-12-18 10:00:05+09:00', '2026-12-18 10:00:07+09:00', 'OK', 1.406, 110, 1.8, 'NORMAL', 't'),
                       ('d0000000-0000-4000-8000-000000000001', 'M01', 'DT-1', 1, 'L', 'PRODUCTION', 'S04_STANDARD',
                        '2026-12-18 10:00:00+09:00', '2026-12-18 10:00:02+09:00', 'NOK', NULL, NULL, 1.2, 'NORMAL', 't')""");
        jdbcTemplate.update("""
                INSERT INTO incident (machine_id, status, first_at, last_at)
                VALUES ('M01', 'NEW', '2026-12-18 10:00:02+09:00', '2026-12-18 10:00:02+09:00')""");
        Long incidentId = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        jdbcTemplate.update("""
                        INSERT INTO alert (incident_id, run_id, type, metrics, occurred_at)
                        VALUES (?, 'd0000000-0000-4000-8000-000000000001', 'NOK', JSON_ARRAY(), '2026-12-18 10:00:02+09:00')""",
                incidentId);
        jdbcTemplate.update("""
                INSERT INTO inspection (product_id, inspector_id, result, note, inspected_at)
                VALUES ('DT-1', ?, 'FAIL', '토크 부족', '2026-12-18 13:00:00+09:00')""", quality.getId());
        Long inspectionId = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        jdbcTemplate.update("""
                        INSERT INTO quality_event (product_id, actor_id, incident_id, inspection_id, event_type,
                                                   from_status, to_status, reason, occurred_at)
                        VALUES ('DT-1', ?, NULL, ?, 'INSPECT', 'HOLD', 'HOLD', '토크 부족', '2026-12-18 13:00:00+09:00'),
                               ('DT-1', NULL, ?, NULL, 'AUTO_HOLD', 'WAITING', 'HOLD', '자동 보류: NOK', '2026-12-18 10:00:02+09:00')""",
                quality.getId(), inspectionId, incidentId);

        mockMvc.perform(get("/api/v1/products/{id}", "DT-1").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.product.id").value("DT-1"))
                .andExpect(jsonPath("$.product.status").value("HOLD"))
                .andExpect(jsonPath("$.product.leftResult").value("NOK"))
                .andExpect(jsonPath("$.product.holdReason").value("자동 보류: NOK"))
                .andExpect(jsonPath("$.product.version").value(1))
                .andExpect(jsonPath("$.runs.length()").value(2))
                .andExpect(jsonPath("$.runs[0].position").value("L"))
                .andExpect(jsonPath("$.runs[0].finalTorqueNm").doesNotExist())
                .andExpect(jsonPath("$.runs[1].position").value("R"))
                .andExpect(jsonPath("$.runs[1].finalTorqueNm").value(1.406))
                .andExpect(jsonPath("$.alerts.length()").value(1))
                .andExpect(jsonPath("$.alerts[0].incidentId").value(String.valueOf(incidentId)))
                .andExpect(jsonPath("$.alerts[0].type").value("NOK"))
                .andExpect(jsonPath("$.inspections[0].result").value("FAIL"))
                .andExpect(jsonPath("$.inspections[0].inspectorName").value("검사담당"))
                .andExpect(jsonPath("$.qualityEvents.length()").value(2))
                .andExpect(jsonPath("$.qualityEvents[0].eventType").value("AUTO_HOLD"))
                .andExpect(jsonPath("$.qualityEvents[0].actorId").doesNotExist())
                .andExpect(jsonPath("$.qualityEvents[0].incidentId").value(String.valueOf(incidentId)))
                .andExpect(jsonPath("$.qualityEvents[1].eventType").value("INSPECT"))
                .andExpect(jsonPath("$.qualityEvents[1].inspectionId").value(String.valueOf(inspectionId)));
    }

    @Test
    void 없는_제품이면_404로_응답한다() throws Exception {
        mockMvc.perform(get("/api/v1/products/{id}", "NO-SUCH").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }
}