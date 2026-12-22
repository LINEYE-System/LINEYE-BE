package com.lineye.lineye_be.alert.controller;

import static org.hamcrest.Matchers.empty;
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
class AlertDetailTest {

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
    private String qualityToken;

    @BeforeEach
    void setUp() {
        producer = createMember("detail01", Role.PRODUCTION);
        producerToken = tokenService.createAccessToken(producer);
        qualityToken = tokenService.createAccessToken(createMember("detail02", Role.QUALITY));
    }

    @Test
    void 대응_건_상세를_조회하고_미접수면_접수할_수_있다() throws Exception {
        Long id = insertIncident("M01", "NEW", null);
        String nokRun = insertRunWithAlert(id, "M01", "D-P1", 1, "NOK", "JSON_ARRAY()", "2026-12-18 09:10:00+09:00");
        insertRunWithAlert(id, "M01", "D-P2", 2, "SPC", "JSON_ARRAY('TOTAL_TIME', 'FINAL_TORQUE')", "2026-12-18 09:25:00+09:00");
        jdbcTemplate.update("INSERT INTO incident_product (incident_id, product_id, reason) VALUES (?, 'D-P1', '자동 보류')", id);

        mockMvc.perform(get("/api/v1/alerts/{id}", id).header(HttpHeaders.AUTHORIZATION, "Bearer " + producerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.incident.id").value(String.valueOf(id)))
                .andExpect(jsonPath("$.incident.status").value("NEW"))
                .andExpect(jsonPath("$.incident.version").value(0))
                .andExpect(jsonPath("$.alerts.length()").value(2))
                .andExpect(jsonPath("$.alerts[0].type").value("NOK"))
                .andExpect(jsonPath("$.alerts[0].runId").value(nokRun))
                .andExpect(jsonPath("$.alerts[0].metrics", empty()))
                .andExpect(jsonPath("$.alerts[1].metrics[0]").value("TOTAL_TIME"))
                .andExpect(jsonPath("$.alerts[1].metrics[1]").value("FINAL_TORQUE"))
                .andExpect(jsonPath("$.runs.length()").value(2))
                .andExpect(jsonPath("$.runs[0].productId").value("D-P1"))
                .andExpect(jsonPath("$.relatedProductCount").value(1))
                .andExpect(jsonPath("$.responses", empty()))
                .andExpect(jsonPath("$.analyses", empty()))
                .andExpect(jsonPath("$.allowedActions[0]").value("CLAIM"));
    }

    @Test
    void 조치_기록_작성은_담당자에게만_보인다() throws Exception {
        Long id = insertIncident("M02", "IN_PROGRESS", producer.getId());

        mockMvc.perform(get("/api/v1/alerts/{id}", id).header(HttpHeaders.AUTHORIZATION, "Bearer " + producerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.incident.assigneeName").value("상세테스트"))
                .andExpect(jsonPath("$.allowedActions[0]").value("WRITE_RESPONSE"));

        // 품질 담당자에게는 작성 대신 제품 연결(끝나지 않은 대응 건)만 보인다
        mockMvc.perform(get("/api/v1/alerts/{id}", id).header(HttpHeaders.AUTHORIZATION, "Bearer " + qualityToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.allowedActions.length()").value(1))
                .andExpect(jsonPath("$.allowedActions[0]").value("LINK_PRODUCTS"));
    }

    @Test
    void 조치_기록이_있으면_responses에_보이고_작성_행동은_빠진다() throws Exception {
        Long id = insertIncident("M03", "IN_PROGRESS", producer.getId());
        // MyBatis가 읽기 전에 넣는다 (테스트 트랜잭션 안의 1차 캐시). 삭제된 기록은 보이지 않아야 한다
        jdbcTemplate.update("""
                INSERT INTO response_record (incident_id, author_id, title, inspection_note, action_note, deleted_at)
                VALUES (?, ?, '지운 초안', '점검', '조치', CURRENT_TIMESTAMP(6))""", id, producer.getId());
        jdbcTemplate.update("""
                INSERT INTO response_record (incident_id, author_id, title, inspection_note, action_note)
                VALUES (?, ?, '토크 점검', '점검', '조치')""", id, producer.getId());

        mockMvc.perform(get("/api/v1/alerts/{id}", id).header(HttpHeaders.AUTHORIZATION, "Bearer " + producerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.responses.length()").value(1))
                .andExpect(jsonPath("$.responses[0].title").value("토크 점검"))
                .andExpect(jsonPath("$.responses[0].alertId").value(String.valueOf(id)))
                .andExpect(jsonPath("$.responses[0].status").value("DRAFT"))
                .andExpect(jsonPath("$.allowedActions.length()").value(1))
                .andExpect(jsonPath("$.allowedActions[0]").value("ANALYZE"));
    }

    @Test
    void 제출된_대응_건이면_품질_담당자에게_검토_행동이_보인다() throws Exception {
        Long id = insertIncident("M04", "SUBMITTED", producer.getId());

        mockMvc.perform(get("/api/v1/alerts/{id}", id).header(HttpHeaders.AUTHORIZATION, "Bearer " + qualityToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.allowedActions.length()").value(2))
                .andExpect(jsonPath("$.allowedActions[0]").value("REVIEW_RESPONSE"))
                .andExpect(jsonPath("$.allowedActions[1]").value("LINK_PRODUCTS"));

        // 생산 담당자는 제출 뒤에도 AI 분석만 할 수 있다
        mockMvc.perform(get("/api/v1/alerts/{id}", id).header(HttpHeaders.AUTHORIZATION, "Bearer " + producerToken))
                .andExpect(jsonPath("$.allowedActions.length()").value(1))
                .andExpect(jsonPath("$.allowedActions[0]").value("ANALYZE"));
    }

    @Test
    void AI_분석은_요청_순서대로_보이고_종료된_대응_건에는_분석_행동이_없다() throws Exception {
        Long id = insertIncident("M05", "IN_PROGRESS", producer.getId());
        Long closedId = insertIncident("M05", "CLOSED", producer.getId());
        // 늦게 요청한 것을 먼저 넣어도 요청 시각 순서로 나온다
        insertAnalysis(id, "FAILED", null, "2026-12-18 11:00:00+09:00");
        insertAnalysis(id, "SUCCESS", "{\"summary\":\"토크가 높습니다\"}", "2026-12-18 10:00:00+09:00");

        mockMvc.perform(get("/api/v1/alerts/{id}", id).header(HttpHeaders.AUTHORIZATION, "Bearer " + producerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.analyses.length()").value(2))
                .andExpect(jsonPath("$.analyses[0].status").value("SUCCESS"))
                .andExpect(jsonPath("$.analyses[0].summary").value("토크가 높습니다"))
                .andExpect(jsonPath("$.analyses[0].alertId").value(String.valueOf(id)))
                .andExpect(jsonPath("$.analyses[1].status").value("FAILED"))
                .andExpect(jsonPath("$.allowedActions[0]").value("WRITE_RESPONSE"))
                .andExpect(jsonPath("$.allowedActions[1]").value("ANALYZE"));

        mockMvc.perform(get("/api/v1/alerts/{id}", closedId).header(HttpHeaders.AUTHORIZATION, "Bearer " + producerToken))
                .andExpect(jsonPath("$.analyses", empty()))
                .andExpect(jsonPath("$.allowedActions", empty()));
    }

    @Test
    void 생산_지속_판단_이력과_종료_정보가_보인다() throws Exception {
        Long id = insertIncident("M06", "CLOSED", producer.getId());
        jdbcTemplate.update("""
                UPDATE incident SET closed_at = '2026-12-18 12:00:00+09:00', closed_by = ?, close_reason = '조치 완료'
                WHERE id = ?""", producer.getId(), id);
        // 늦게 판단한 것을 먼저 넣어도 판단 시각 순서로 나온다
        insertDecision(id, "두 번째 판단", "2026-12-18 11:00:00+09:00");
        insertDecision(id, "첫 번째 판단", "2026-12-18 10:00:00+09:00");

        mockMvc.perform(get("/api/v1/alerts/{id}", id).header(HttpHeaders.AUTHORIZATION, "Bearer " + qualityToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.incident.closedBy").value(String.valueOf(producer.getId())))
                .andExpect(jsonPath("$.incident.closedByName").value("상세테스트"))
                .andExpect(jsonPath("$.incident.closeReason").value("조치 완료"))
                .andExpect(jsonPath("$.productionDecisions.length()").value(2))
                .andExpect(jsonPath("$.productionDecisions[0].reason").value("첫 번째 판단"))
                .andExpect(jsonPath("$.productionDecisions[0].actorName").value("상세테스트"))
                .andExpect(jsonPath("$.productionDecisions[1].reason").value("두 번째 판단"));
    }

    @Test
    void 없는_대응_건이면_404로_응답한다() throws Exception {
        mockMvc.perform(get("/api/v1/alerts/{id}", 999999).header(HttpHeaders.AUTHORIZATION, "Bearer " + producerToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    private Member createMember(String loginId, Role role) {
        Member member = new Member();
        member.setLoginId(loginId);
        member.setPasswordHash("hash");
        member.setName("상세테스트");
        memberMapper.insert(member);
        jdbcTemplate.update("UPDATE member SET role = ? WHERE id = ?", role.name(), member.getId());
        member.setRole(role);
        return member;
    }

    private Long insertIncident(String machineId, String status, Long assigneeId) {
        jdbcTemplate.update("""
                        INSERT INTO incident (machine_id, status, assignee_id, first_at, last_at)
                        VALUES (?, ?, ?, '2026-12-18 09:10:00+09:00', '2026-12-18 09:25:00+09:00')""",
                machineId, status, assigneeId);
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private void insertAnalysis(Long incidentId, String status, String response, String createdAt) {
        jdbcTemplate.update("""
                        INSERT INTO ai_analysis (machine_id, incident_id, requester_id, position, sample_limit, question,
                                                 context_snapshot, status, response, created_at)
                        VALUES ('M05', ?, ?, 'L', 50, '원인은?', JSON_OBJECT(), ?, ?, ?)""",
                incidentId, producer.getId(), status, response, createdAt);
    }

    private void insertDecision(Long incidentId, String reason, String decidedAt) {
        jdbcTemplate.update("""
                INSERT INTO production_decision (incident_id, actor_id, reason, decided_at)
                VALUES (?, ?, ?, ?)""", incidentId, producer.getId(), reason, decidedAt);
    }

    // 제품 → 체결 작업 → 경보 순서로 넣고 작업 id를 돌려준다 (metrics는 SQL 식 그대로 넣음)
    private String insertRunWithAlert(Long incidentId, String machineId, String productId, long sequence,
                                      String type, String metricsSql, String at) {
        jdbcTemplate.update("INSERT INTO product (id, machine_id) VALUES (?, ?)", productId, machineId);
        String runId = UUID.randomUUID().toString();
        jdbcTemplate.update("""
                        INSERT INTO tightening_run (event_id, machine_id, product_id, sequence, position, mode, program_key,
                                                    started_at, ended_at, result, spc_status, payload_hash)
                        VALUES (?, ?, ?, ?, 'L', 'PRODUCTION', 'S04_STANDARD', ?, ?, 'OK', 'NORMAL', 'test')""",
                runId, machineId, productId, sequence, at, at);
        jdbcTemplate.update("INSERT INTO alert (incident_id, run_id, type, metrics, occurred_at) VALUES (?, ?, ?, "
                + metricsSql + ", ?)", incidentId, runId, type, at);
        return runId;
    }
}