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
class RelatedProductListTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MemberMapper memberMapper;

    @Autowired
    private TokenService tokenService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String token;
    private Long incidentId;
    private long sequence = 1;

    // 대응 건(M01, 10:00 시작, 끝나지 않음)
    // RP-1 10:30 작업(후보) / RP-2 09:00 작업(기간 밖) / RP-3 09:30 작업이지만 이미 연결 / RP-4 다른 설비
    @BeforeEach
    void setUp() {
        Member member = new Member();
        member.setLoginId("rplist01");
        member.setPasswordHash("hash");
        member.setName("영향테스트");
        memberMapper.insert(member);
        member.setRole(Role.PRODUCTION);
        token = tokenService.createAccessToken(member);

        jdbcTemplate.update("""
                INSERT INTO incident (machine_id, status, first_at, last_at)
                VALUES ('M01', 'NEW', '2026-12-18 10:00:00+09:00', '2026-12-18 10:00:00+09:00')""");
        incidentId = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);

        insertProductWithRun("RP-1", "M01", "READY", "2026-12-18 10:30:00+09:00");
        insertProductWithRun("RP-2", "M01", "READY", "2026-12-18 09:00:00+09:00");
        insertProductWithRun("RP-3", "M01", "HOLD", "2026-12-18 09:30:00+09:00");
        insertProductWithRun("RP-4", "M02", "READY", "2026-12-18 10:30:00+09:00");
        jdbcTemplate.update("INSERT INTO incident_product (incident_id, product_id, reason) VALUES (?, 'RP-3', '자동 보류: NOK')",
                incidentId);
    }

    @Test
    void 기본_기간의_후보와_이미_연결된_제품을_첫_체결_순으로_보여준다() throws Exception {
        mockMvc.perform(get("/api/v1/alerts/{id}/related-products", incidentId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.items[0].id").value("RP-3"))
                .andExpect(jsonPath("$.items[0].linked").value(true))
                .andExpect(jsonPath("$.items[0].linkReason").value("자동 보류: NOK"))
                .andExpect(jsonPath("$.items[0].status").value("HOLD"))
                .andExpect(jsonPath("$.items[1].id").value("RP-1"))
                .andExpect(jsonPath("$.items[1].linked").value(false))
                .andExpect(jsonPath("$.items[1].linkReason").doesNotExist());

        // 기간을 경보 이전까지 넓히면 RP-2도 후보가 된다 (다른 설비 RP-4는 계속 제외)
        mockMvc.perform(get("/api/v1/alerts/{id}/related-products", incidentId)
                        .param("from", "2026-12-18T08:00:00+09:00")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items[0].id").value("RP-2"));
    }

    @Test
    void 없는_대응_건이면_404로_응답한다() throws Exception {
        mockMvc.perform(get("/api/v1/alerts/{id}/related-products", 999999)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    // 기간은 체결 종료 시각(ended_at) 기준. 여기서는 시작·종료를 같은 시각으로 넣는다
    private void insertProductWithRun(String id, String machineId, String status, String at) {
        jdbcTemplate.update("INSERT INTO product (id, machine_id, status) VALUES (?, ?, ?)", id, machineId, status);
        jdbcTemplate.update("""
                        INSERT INTO tightening_run (event_id, machine_id, product_id, sequence, position, mode, program_key,
                                                    started_at, ended_at, result, spc_status, payload_hash)
                        VALUES (?, ?, ?, ?, 'L', 'PRODUCTION', 'S04_STANDARD', ?, ?, 'OK', 'NORMAL', 'test')""",
                UUID.randomUUID().toString(), machineId, id, sequence++, at, at);
    }
}