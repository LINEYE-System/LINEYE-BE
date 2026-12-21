package com.lineye.lineye_be.product.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.lineye.lineye_be.TestcontainersConfiguration;
import com.lineye.lineye_be.member.dto.Member;
import com.lineye.lineye_be.member.dto.Role;
import com.lineye.lineye_be.member.mapper.MemberMapper;
import com.lineye.lineye_be.member.service.TokenService;

import java.util.UUID;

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
class ProductListTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MemberMapper memberMapper;

    @Autowired
    private TokenService tokenService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String token;
    private long sequence = 1;

    // LT-A(M01, HOLD, 왼쪽 NOK) / LT-B(M01, READY, 좌우 OK) / LT-C(M02, WAITING, 왼쪽만) / LT-T(시험 가동 제품)
    @BeforeEach
    void setUp() {
        Member member = new Member();
        member.setLoginId("plist01");
        member.setPasswordHash("hash");
        member.setName("제품테스트");
        memberMapper.insert(member);
        member.setRole(Role.PRODUCTION);
        token = tokenService.createAccessToken(member);

        insertProduct("LT-A", "M01", "HOLD", "2026-12-18 10:00:00+09:00");
        insertRun("LT-A", "M01", "L", "NOK");
        insertEvent("LT-A", "AUTO_HOLD", "자동 보류: NOK", "2026-12-18 10:00:02+09:00");
        insertEvent("LT-A", "MANUAL_HOLD", "추가 보류 사유", "2026-12-18 12:00:00+09:00");

        insertProduct("LT-B", "M01", "READY", "2026-12-18 11:00:00+09:00");
        insertRun("LT-B", "M01", "L", "OK");
        insertRun("LT-B", "M01", "R", "OK");

        insertProduct("LT-C", "M02", "WAITING", "2026-12-18 09:00:00+09:00");
        insertRun("LT-C", "M02", "L", "OK");

        // 시험 가동 제품은 시험 세션이 있어야 만들 수 있다
        jdbcTemplate.update("""
                INSERT INTO incident (machine_id, status, first_at, last_at)
                VALUES ('M06', 'NEW', '2026-12-18 08:00:00+09:00', '2026-12-18 08:00:00+09:00')""");
        Long incidentId = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        jdbcTemplate.update("INSERT INTO test_session (machine_id, incident_id, requested_by) VALUES ('M06', ?, ?)",
                incidentId, member.getId());
        Long sessionId = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        jdbcTemplate.update("""
                INSERT INTO product (id, machine_id, mode, test_session_id, status, created_at)
                VALUES ('LT-T', 'M06', 'TEST', ?, 'READY', '2026-12-18 13:00:00+09:00')""", sessionId);
    }

    @Test
    void 목록은_시험_제품을_빼고_최신순이며_좌우_결과와_보류_사유를_보여준다() throws Exception {
        mockMvc.perform(get("/api/v1/products").param("productId", "LT-")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items[0].id").value("LT-B"))
                .andExpect(jsonPath("$.items[0].leftResult").value("OK"))
                .andExpect(jsonPath("$.items[0].rightResult").value("OK"))
                .andExpect(jsonPath("$.items[0].holdReason").doesNotExist())
                .andExpect(jsonPath("$.items[1].id").value("LT-A"))
                .andExpect(jsonPath("$.items[1].status").value("HOLD"))
                .andExpect(jsonPath("$.items[1].leftResult").value("NOK"))
                .andExpect(jsonPath("$.items[1].rightResult").doesNotExist())
                .andExpect(jsonPath("$.items[1].holdReason").value("추가 보류 사유"))
                .andExpect(jsonPath("$.items[1].createdAt").value("2026-12-18T10:00:00+09:00"))
                .andExpect(jsonPath("$.items[2].id").value("LT-C"));
    }

    @Test
    void 설비_상태_기간으로_거를_수_있다() throws Exception {
        mockMvc.perform(get("/api/v1/products").param("productId", "LT-").param("status", "HOLD")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value("LT-A"));

        mockMvc.perform(get("/api/v1/products").param("productId", "LT-").param("machineId", "M02")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value("LT-C"));

        // [from, to): 10:00은 포함, 11:00은 to와 같아서 제외
        mockMvc.perform(get("/api/v1/products").param("productId", "LT-")
                        .param("from", "2026-12-18T10:00:00+09:00").param("to", "2026-12-18T11:00:00+09:00")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value("LT-A"));

        mockMvc.perform(get("/api/v1/products").param("status", "ABC")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("status"));
    }

    private void insertProduct(String id, String machineId, String status, String createdAt) {
        jdbcTemplate.update("INSERT INTO product (id, machine_id, status, created_at) VALUES (?, ?, ?, ?)",
                id, machineId, status, createdAt);
    }

    private void insertRun(String productId, String machineId, String position, String result) {
        jdbcTemplate.update("""
                        INSERT INTO tightening_run (event_id, machine_id, product_id, sequence, position, mode, program_key,
                                                    started_at, ended_at, result, spc_status, payload_hash)
                        VALUES (?, ?, ?, ?, ?, 'PRODUCTION', 'S04_STANDARD', '2026-12-18 10:00:00+09:00',
                                '2026-12-18 10:00:02+09:00', ?, 'NORMAL', 'test')""",
                UUID.randomUUID().toString(), machineId, productId, sequence++, position, result);
    }

    private void insertEvent(String productId, String type, String reason, String at) {
        jdbcTemplate.update("""
                INSERT INTO quality_event (product_id, event_type, from_status, to_status, reason, occurred_at)
                VALUES (?, ?, 'WAITING', 'HOLD', ?, ?)""", productId, type, reason, at);
    }
}