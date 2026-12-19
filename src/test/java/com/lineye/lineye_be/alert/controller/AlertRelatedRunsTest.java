package com.lineye.lineye_be.alert.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.lineye.lineye_be.TestcontainersConfiguration;
import com.lineye.lineye_be.member.dto.Member;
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

import java.util.UUID;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AlertRelatedRunsTest {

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
    private String firstRun;

    @BeforeEach
    void setUp() {
        Member member = new Member();
        member.setLoginId("related01");
        member.setPasswordHash("hash");
        member.setName("관련작업테스트");
        memberMapper.insert(member);
        token = tokenService.createAccessToken(memberMapper.findById(member.getId()).orElseThrow());

        // M01 대응 건: 09:10 최초 경보, 10:00 종료
        jdbcTemplate.update("""
                INSERT INTO incident (machine_id, status, first_at, last_at, closed_at)
                VALUES ('M01', 'CLOSED', '2026-12-18 09:10:00+09:00', '2026-12-18 09:30:00+09:00',
                        '2026-12-18 10:00:00+09:00')""");
        incidentId = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);

        insertRun("M01", "R-P0", 1, "2026-12-18 09:00:00+09:00");             // 경보 전
        firstRun = insertRun("M01", "R-P1", 2, "2026-12-18 09:10:00+09:00");  // from과 같은 시각: 포함
        insertRun("M01", "R-P2", 3, "2026-12-18 09:30:00+09:00");
        insertRun("M01", "R-P3", 4, "2026-12-18 10:00:00+09:00");             // to와 같은 시각: 제외
        insertRun("M02", "R-P4", 1, "2026-12-18 09:30:00+09:00");             // 다른 설비: 제외
    }

    @Test
    void 기간을_비우면_대응_건_기간의_같은_설비_작업만_나온다() throws Exception {
        mockMvc.perform(get("/api/v1/alerts/{id}/related-runs", incidentId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].runId").value(firstRun))
                .andExpect(jsonPath("$.items[1].productId").value("R-P2"));
    }

    @Test
    void from을_앞당기면_경보_이전_작업도_나오고_페이지로_나눈다() throws Exception {
        mockMvc.perform(get("/api/v1/alerts/{id}/related-runs", incidentId)
                        .param("from", "2026-12-18T08:00:00+09:00")
                        .param("size", "2")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].productId").value("R-P0"));
    }

    private String insertRun(String machineId, String productId, long sequence, String endedAt) {
        jdbcTemplate.update("INSERT INTO product (id, machine_id) VALUES (?, ?)", productId, machineId);
        String runId = UUID.randomUUID().toString();
        jdbcTemplate.update("""
                        INSERT INTO tightening_run (event_id, machine_id, product_id, sequence, position, mode, program_key,
                                                    started_at, ended_at, result, spc_status, payload_hash)
                        VALUES (?, ?, ?, ?, 'L', 'PRODUCTION', 'S04_STANDARD', ?, ?, 'OK', 'NORMAL', 'test')""",
                runId, machineId, productId, sequence, endedAt, endedAt);
        return runId;
    }
}