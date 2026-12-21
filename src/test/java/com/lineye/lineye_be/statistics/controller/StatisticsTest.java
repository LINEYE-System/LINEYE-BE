package com.lineye.lineye_be.statistics.controller;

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

import java.util.UUID;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class StatisticsTest {

    private static final String FROM = "2026-12-18T00:00:00+09:00";
    private static final String TO = "2026-12-19T00:00:00+09:00";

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

    // M07 12-18: 제품 3개(폐기·승인·보류), 작업 4건(OK 정상, OK 이상, NOK 미평가, OK 정상), 경보 2개
    // 범위 밖: 12-17 작업 1건, 다른 설비 M08 작업 1건, 시험 가동 작업 1건
    @BeforeEach
    void setUp() {
        Member member = new Member();
        member.setLoginId("stat01");
        member.setPasswordHash("hash");
        member.setName("통계테스트");
        memberMapper.insert(member);
        member.setRole(Role.PRODUCTION);    // 가입 기본 역할 (토큰에 들어감)
        token = tokenService.createAccessToken(member);

        jdbcTemplate.update("""
                INSERT INTO incident (machine_id, status, first_at, last_at)
                VALUES ('M07', 'NEW', '2026-12-18 09:00:00+09:00', '2026-12-18 09:00:00+09:00')""");
        incidentId = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);

        insertProduct("ST-1", "M07", "SCRAPPED", "2026-12-18 09:00:00+09:00");
        insertProduct("ST-2", "M07", "APPROVED", "2026-12-18 10:00:00+09:00");
        insertProduct("ST-3", "M07", "HOLD", "2026-12-18 11:00:00+09:00");
        insertRun("ST-1", "M07", 1, "L", "OK", "NORMAL", "2026-12-18 09:00:00+09:00");
        String abnormal = insertRun("ST-1", "M07", 2, "R", "OK", "ABNORMAL", "2026-12-18 09:01:00+09:00");
        String nok = insertRun("ST-2", "M07", 3, "L", "NOK", "NOT_EVALUATED", "2026-12-18 10:00:00+09:00");
        insertRun("ST-3", "M07", 4, "L", "OK", "NORMAL", "2026-12-18 23:59:59+09:00");
        insertAlert(abnormal, "SPC", "2026-12-18 09:01:00+09:00");
        insertAlert(nok, "NOK", "2026-12-18 10:00:00+09:00");

        // 범위 밖: 전날 작업, 다른 설비 작업
        insertRun("ST-2", "M07", 5, "R", "NOK", "ABNORMAL", "2026-12-17 23:59:59+09:00");
        insertProduct("ST-9", "M08", "READY", "2026-12-18 12:00:00+09:00");
        insertRun("ST-9", "M08", 1, "L", "NOK", "NORMAL", "2026-12-18 12:00:00+09:00");

        // 시험 가동 작업·제품은 세지 않는다
        jdbcTemplate.update("INSERT INTO test_session (machine_id, incident_id, requested_by) VALUES ('M07', ?, ?)",
                incidentId, member.getId());
        Long sessionId = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        jdbcTemplate.update("""
                INSERT INTO product (id, machine_id, mode, test_session_id, status, created_at)
                VALUES ('ST-T', 'M07', 'TEST', ?, 'SCRAPPED', '2026-12-18 13:00:00+09:00')""", sessionId);
        jdbcTemplate.update("""
                        INSERT INTO tightening_run (event_id, machine_id, product_id, sequence, position, mode, test_session_id,
                                                    program_key, started_at, ended_at, result, spc_status, payload_hash)
                        VALUES (?, 'M07', 'ST-T', 6, 'L', 'TEST', ?, 'S04_STANDARD',
                                '2026-12-18 13:00:00+09:00', '2026-12-18 13:00:00+09:00', 'NOK', 'ABNORMAL', 'test')""",
                UUID.randomUUID().toString(), sessionId);
    }

    @Test
    void 기간과_설비로_정규_생산만_세고_비율의_분모를_함께_준다() throws Exception {
        mockMvc.perform(get("/api/v1/statistics").param("from", FROM).param("to", TO).param("machineId", "M07")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.from").value(FROM))
                .andExpect(jsonPath("$.machineId").value("M07"))
                .andExpect(jsonPath("$.runCounts.total").value(4))
                .andExpect(jsonPath("$.runCounts.nok").value(1))
                .andExpect(jsonPath("$.runCounts.nokRate").value(0.25))
                .andExpect(jsonPath("$.productCounts.total").value(3))
                .andExpect(jsonPath("$.productCounts.decided").value(2))
                .andExpect(jsonPath("$.productCounts.scrapRate").value(0.5))
                .andExpect(jsonPath("$.spcCounts.normal").value(2))
                .andExpect(jsonPath("$.spcCounts.abnormal").value(1))
                .andExpect(jsonPath("$.spcCounts.notEvaluated").value(1))
                .andExpect(jsonPath("$.spcCounts.abnormalRate").value(0.3333))
                .andExpect(jsonPath("$.alerts.total").value(2))
                .andExpect(jsonPath("$.alerts.spc").value(1));

        // 설비를 빼면 M08 작업까지
        mockMvc.perform(get("/api/v1/statistics").param("from", FROM).param("to", TO)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(jsonPath("$.machineId").doesNotExist())
                .andExpect(jsonPath("$.runCounts.total").value(5))
                .andExpect(jsonPath("$.runCounts.nok").value(2));
    }

    @Test
    void 분모가_0이면_비율은_null이고_시작이_끝보다_늦으면_400이다() throws Exception {
        mockMvc.perform(get("/api/v1/statistics").param("from", FROM).param("to", TO).param("machineId", "M05")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.runCounts.total").value(0))
                .andExpect(jsonPath("$.runCounts.nokRate").value(nullValue()))
                .andExpect(jsonPath("$.productCounts.scrapRate").value(nullValue()))
                .andExpect(jsonPath("$.spcCounts.abnormalRate").value(nullValue()));

        mockMvc.perform(get("/api/v1/statistics").param("from", TO).param("to", FROM)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("from"));
    }

    @Test
    void 추이는_빈_구간도_0으로_채우고_단위마다_조회_기간_한도가_있다() throws Exception {
        // 하루 단위: 12-17(전날 NOK 1건)과 12-18
        mockMvc.perform(get("/api/v1/statistics").param("from", "2026-12-17T00:00:00+09:00").param("to", TO)
                        .param("machineId", "M07")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bucket").value("DAY"))
                .andExpect(jsonPath("$.series.length()").value(2))
                .andExpect(jsonPath("$.series[0].start").value("2026-12-17T00:00:00+09:00"))
                .andExpect(jsonPath("$.series[0].runNok").value(1))
                .andExpect(jsonPath("$.series[0].nokRate").value(1.0))
                .andExpect(jsonPath("$.series[1].runTotal").value(4))
                .andExpect(jsonPath("$.series[1].spcAbnormal").value(1))
                .andExpect(jsonPath("$.series[1].alertTotal").value(2));

        // 시간 단위: 9시(2건) · 10시(1건) · 11시(없음 → 0, 비율 null)
        mockMvc.perform(get("/api/v1/statistics").param("from", "2026-12-18T09:00:00+09:00")
                        .param("to", "2026-12-18T12:00:00+09:00").param("machineId", "M07").param("bucket", "HOUR")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(jsonPath("$.series.length()").value(3))
                .andExpect(jsonPath("$.series[0].runTotal").value(2))
                .andExpect(jsonPath("$.series[1].start").value("2026-12-18T10:00:00+09:00"))
                .andExpect(jsonPath("$.series[1].alertTotal").value(1))
                .andExpect(jsonPath("$.series[2].runTotal").value(0))
                .andExpect(jsonPath("$.series[2].nokRate").value(nullValue()));

        // 시간 단위로 8일, 없는 단위는 400
        mockMvc.perform(get("/api/v1/statistics").param("from", "2026-12-10T00:00:00+09:00").param("to", TO)
                        .param("bucket", "HOUR")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("bucket"));
        mockMvc.perform(get("/api/v1/statistics").param("bucket", "WEEK")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("bucket"));
    }

    private void insertProduct(String id, String machineId, String status, String createdAt) {
        jdbcTemplate.update("INSERT INTO product (id, machine_id, status, created_at) VALUES (?, ?, ?, ?)",
                id, machineId, status, createdAt);
    }

    private String insertRun(String productId, String machineId, long sequence, String position, String result,
                             String spcStatus, String endedAt) {
        String runId = UUID.randomUUID().toString();
        jdbcTemplate.update("""
                        INSERT INTO tightening_run (event_id, machine_id, product_id, sequence, position, mode, program_key,
                                                    started_at, ended_at, result, spc_status, payload_hash)
                        VALUES (?, ?, ?, ?, ?, 'PRODUCTION', 'S04_STANDARD', ?, ?, ?, ?, 'test')""",
                runId, machineId, productId, sequence, position, endedAt, endedAt, result, spcStatus);
        return runId;
    }

    private void insertAlert(String runId, String type, String occurredAt) {
        jdbcTemplate.update("INSERT INTO alert (incident_id, run_id, type, occurred_at) VALUES (?, ?, ?, ?)",
                incidentId, runId, type, occurredAt);
    }
}