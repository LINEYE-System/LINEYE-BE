package com.lineye.lineye_be.ingest.controller;

import com.lineye.lineye_be.TestcontainersConfiguration;
import com.lineye.lineye_be.machine.service.ApiKeyService;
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
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class IngestControllerTest {

    private static final String PATH = "/api/v1/ingest/runs";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ApiKeyService apiKeyService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JsonMapper jsonMapper;

    @Autowired
    private MemberMapper memberMapper;

    @Autowired
    private TokenService tokenService;

    private String apiKey;

    @BeforeEach
    void setUp() {
        apiKey = apiKeyService.registerKey("M01");
    }

    @Test
    void 신규_체결_결과를_DB에_저장하고_201을_반환한다() throws Exception {
        Map<String, Object> request = createRequest();

        ingest(request)
                .andExpect(status().isCreated())
                .andExpect(content().string(""));

        String eventId = (String) request.get("eventId");
        String productId = (String) request.get("productId");

        assertThat(count(
                "SELECT COUNT(*) FROM product WHERE id = ?", productId
        )).isEqualTo(1);
        assertThat(count(
                "SELECT COUNT(*) FROM tightening_run WHERE event_id = ?", eventId
        )).isEqualTo(1);
        assertThat(count(
                "SELECT COUNT(*) FROM tightening_step WHERE run_id = ?", eventId
        )).isEqualTo(2);

        Map<String, Object> run = jdbcTemplate.queryForMap(
                "SELECT * FROM tightening_run WHERE event_id = ?", eventId);

        assertThat(run.get("machine_id")).isEqualTo("M01");
        assertThat(run.get("position")).isEqualTo("L");
        assertThat(run.get("mode")).isEqualTo("PRODUCTION");
        assertThat(run.get("result")).isEqualTo("OK");
        assertThat(run.get("program_key")).isEqualTo("S04_STANDARD");
        assertThat(run.get("spc_status")).isEqualTo("NORMAL");
        assertThat(count("SELECT COUNT(*) FROM alert WHERE run_id = ?", eventId)).isZero();
        assertThat(count("SELECT COUNT(*) FROM incident WHERE machine_id = 'M01'")).isZero();
        assertThat((String) run.get("payload_hash")).hasSize(64);
        assertThat((BigDecimal) run.get("final_torque_nm"))
                .isEqualByComparingTo("1.406");

        List<Map<String, Object>> evaluations = jdbcTemplate.queryForList("""
                SELECT e.metric, e.value, e.mr_value, e.i_signal, e.mr_signal, b.version
                FROM spc_evaluation e
                JOIN spc_baseline b ON b.id = e.baseline_id
                WHERE e.run_id = ?
                ORDER BY FIELD(e.metric, 'FINAL_TORQUE', 'FINAL_ANGLE', 'TOTAL_TIME')
                """, eventId);

        assertThat(evaluations).hasSize(3);
        assertThat(evaluations).extracting(row -> row.get("metric"))
                .containsExactly("FINAL_TORQUE", "FINAL_ANGLE", "TOTAL_TIME");
        assertThat(evaluations).allSatisfy(row -> {
            assertThat(row.get("version")).isEqualTo(2);
            assertThat(row.get("i_signal")).isEqualTo("NORMAL");
            assertThat(row.get("mr_signal")).isEqualTo("NOT_EVALUATED");
            assertThat(row.get("mr_value")).isNull();
        });

        assertThat(jdbcTemplate.queryForMap(
                "SELECT last_seen_at FROM machine WHERE id = 'M01'"
        ).get("last_seen_at")).isNotNull();
    }

    @Test
    void 동일한_체결_결과를_재전송하면_200을_반환한다() throws Exception {
        Map<String, Object> request = createRequest();

        ingest(request).andExpect(status().isCreated());

        List<Map<String, Object>> originalEvaluations = jdbcTemplate.queryForList(
                "SELECT * FROM spc_evaluation WHERE run_id = ? ORDER BY metric",
                request.get("eventId"));

        // 동일한 데이터는 기준 버전이 바뀌어도 다시 평가하지 않는다.
        jdbcTemplate.update("""
                INSERT INTO spc_baseline (program_key, position, metric, version, sample_count,
                    center_line, mr_mean, i_ucl, i_lcl, mr_ucl, sample_manifest)
                VALUES ('S04_STANDARD', 'L', 'FINAL_TORQUE', 3, 10,
                    1.25, 0.01, 1.30, 1.20, 0.03, 'test')
                """);

        ingest(request)
                .andExpect(status().isOk())
                .andExpect(content().string(""));

        assertThat(originalEvaluations).hasSize(3);
        assertThat(jdbcTemplate.queryForList(
                "SELECT * FROM spc_evaluation WHERE run_id = ? ORDER BY metric",
                request.get("eventId"))).isEqualTo(originalEvaluations);
        assertThat(spcStatus(request)).isEqualTo("NORMAL");

        assertThat(count(
                "SELECT COUNT(*) FROM product WHERE id = ?", request.get("productId")
        )).isEqualTo(1);
        assertThat(count(
                "SELECT COUNT(*) FROM tightening_run WHERE event_id = ?", request.get("eventId")
        )).isEqualTo(1);
        assertThat(count(
                "SELECT COUNT(*) FROM tightening_step WHERE run_id = ?", request.get("eventId")
        )).isEqualTo(2);
    }

    @Test
    void 장비_판정이_OK여도_I_관리한계를_초과하면_SPC_이상으로_저장한다() throws Exception {
        Map<String, Object> request = createRequest();
        request.put("finalTorqueNm", new BigDecimal("1.420000"));

        ingest(request).andExpect(status().isCreated());

        assertThat(spcStatus(request)).isEqualTo("ABNORMAL");
        Map<String, Object> torque = evaluation(request, "FINAL_TORQUE");
        assertThat((BigDecimal) torque.get("value")).isEqualByComparingTo("1.420000");
        assertThat(torque.get("i_signal")).isEqualTo("ABNORMAL");
        assertThat(torque.get("mr_signal")).isEqualTo("NOT_EVALUATED");
        assertThat(evaluation(request, "FINAL_ANGLE").get("i_signal")).isEqualTo("NORMAL");
        assertThat(evaluation(request, "TOTAL_TIME").get("i_signal")).isEqualTo("NORMAL");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT result FROM tightening_run WHERE event_id = ?",
                String.class, request.get("eventId"))).isEqualTo("OK");
        assertAlert(request, "SPC", "FINAL_TORQUE");
    }

    @Test
    void 연속_제품의_같은_체결_위치에서_MR을_계산해_결과를_저장한다() throws Exception {
        Map<String, Object> left = createRequest();
        left.put("finalTorqueNm", new BigDecimal("1.400"));

        Map<String, Object> right = new LinkedHashMap<>(left);
        right.put("eventId", UUID.randomUUID().toString());
        right.put("position", "R");
        right.put("sequence", 90002L);
        right.put("finalTorqueNm", new BigDecimal("1.414"));
        right.put("finalAngleDeg", new BigDecimal("73"));
        right.put("totalTimeSec", new BigDecimal("1.72"));

        Map<String, Object> nextLeft = createRequest();
        nextLeft.put("sequence", 90003L);
        nextLeft.put("finalTorqueNm", new BigDecimal("1.414"));

        ingest(left).andExpect(status().isCreated());
        ingest(right).andExpect(status().isCreated());
        ingest(nextLeft).andExpect(status().isCreated());

        assertThat(spcStatus(left)).isEqualTo("NORMAL");
        assertThat(spcStatus(right)).isEqualTo("NORMAL");
        assertThat(evaluation(left, "FINAL_TORQUE").get("mr_value")).isNull();
        assertThat(evaluation(right, "FINAL_TORQUE").get("mr_value")).isNull();
        assertThat(spcStatus(nextLeft)).isEqualTo("ABNORMAL");

        Map<String, Object> torque = evaluation(nextLeft, "FINAL_TORQUE");
        assertThat((BigDecimal) torque.get("mr_value")).isEqualByComparingTo("0.014");
        assertThat(torque.get("i_signal")).isEqualTo("NORMAL");
        assertThat(torque.get("mr_signal")).isEqualTo("ABNORMAL");
        assertAlert(nextLeft, "SPC", "FINAL_TORQUE");

        for (String metric : List.of("FINAL_ANGLE", "TOTAL_TIME")) {
            Map<String, Object> item = evaluation(nextLeft, metric);
            assertThat((BigDecimal) item.get("mr_value")).isEqualByComparingTo("0");
            assertThat(item.get("mr_signal")).isEqualTo("NORMAL");
        }
    }

    @Test
    void SPC_기준값이_없어도_수집하고_미평가_결과를_저장한다() throws Exception {
        jdbcTemplate.update("UPDATE machine SET program_key = 'NO_BASELINE' WHERE id = 'M01'");
        Map<String, Object> request = createRequest();

        ingest(request).andExpect(status().isCreated());

        assertThat(spcStatus(request)).isEqualTo("NOT_EVALUATED");
        List<Map<String, Object>> evaluations = jdbcTemplate.queryForList(
                "SELECT * FROM spc_evaluation WHERE run_id = ?", request.get("eventId"));

        assertThat(evaluations).hasSize(3);
        assertThat(evaluations).allSatisfy(item -> {
            assertThat(item.get("baseline_id")).isNull();
            assertThat(item.get("value")).isNotNull();
            assertThat(item.get("mr_value")).isNull();
            assertThat(item.get("i_signal")).isEqualTo("NOT_EVALUATED");
            assertThat(item.get("mr_signal")).isEqualTo("NOT_EVALUATED");
            assertThat(item.get("reason")).isEqualTo("SPC 기준값 없음");
        });
        assertAlert(request, "NOT_EVALUATED", "FINAL_TORQUE", "FINAL_ANGLE", "TOTAL_TIME");
    }

    @Test
    void NOK와_SPC_이상을_하나의_대응_건에_저장하고_기존_API에서_조회한다() throws Exception {
        Map<String, Object> request = createRequest();
        request.put("result", "NOK");
        request.put("finalTorqueNm", new BigDecimal("1.420000"));
        request.put("finalAngleDeg", new BigDecimal("1000"));

        ingest(request).andExpect(status().isCreated());

        assertAlert(request, "NOK");
        assertAlert(request, "SPC", "FINAL_TORQUE", "FINAL_ANGLE");
        Long incidentId = incidentId(request);
        assertThat(count("SELECT COUNT(*) FROM alert WHERE incident_id = ?", incidentId)).isEqualTo(2);
        assertThat(count("SELECT COUNT(*) FROM incident WHERE machine_id = 'M01'")).isEqualTo(1);

        Member member = new Member();
        member.setLoginId("ingest-alert-" + UUID.randomUUID());
        member.setPasswordHash("test-hash");
        member.setName("ingest alert test");
        memberMapper.insert(member);
        member.setRole(Role.PRODUCTION);
        String authorization = "Bearer " + tokenService.createAccessToken(member);

        mockMvc.perform(get("/api/v1/alerts").header(HttpHeaders.AUTHORIZATION, authorization)
                        .param("machineId", "M01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(String.valueOf(incidentId)))
                .andExpect(jsonPath("$.items[0].alertCount").value(2));

        mockMvc.perform(get("/api/v1/alerts/{id}", incidentId).header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.incident.status").value("NEW"))
                .andExpect(jsonPath("$.alerts.length()").value(2))
                .andExpect(jsonPath("$.alerts[0].type").value("NOK"))
                .andExpect(jsonPath("$.alerts[0].metrics.length()").value(0))
                .andExpect(jsonPath("$.alerts[1].type").value("SPC"))
                .andExpect(jsonPath("$.alerts[1].metrics[0]").value("FINAL_TORQUE"))
                .andExpect(jsonPath("$.alerts[1].metrics[1]").value("FINAL_ANGLE"))
                .andExpect(jsonPath("$.runs.length()").value(1));

        Map<String, Object> original = jdbcTemplate.queryForMap(
                "SELECT * FROM incident WHERE id = ?", incidentId);
        List<Map<String, Object>> originalAlerts = jdbcTemplate.queryForList(
                "SELECT * FROM alert WHERE incident_id = ? ORDER BY id", incidentId);
        ingest(request).andExpect(status().isOk());
        assertThat(jdbcTemplate.queryForMap("SELECT * FROM incident WHERE id = ?", incidentId))
                .isEqualTo(original);
        assertThat(jdbcTemplate.queryForList(
                "SELECT * FROM alert WHERE incident_id = ? ORDER BY id", incidentId))
                .isEqualTo(originalAlerts);
    }

    @Test
    void 미종료_대응_건에_경보를_연결하고_발생_시각과_버전을_유지한다() throws Exception {
        Map<String, Object> first = createRequest();
        first.put("result", "NOK");
        ingest(first).andExpect(status().isCreated());
        Long incidentId = incidentId(first);
        jdbcTemplate.update("UPDATE incident SET status = 'REVIEWED', version = 5 WHERE id = ?", incidentId);

        Map<String, Object> later = createRequest();
        later.put("result", "NOK");
        later.put("sequence", 90003L);
        later.put("startedAt", "2026-12-22T10:05:00+09:00");
        later.put("endedAt", "2026-12-22T10:05:02+09:00");
        ingest(later).andExpect(status().isCreated());

        Map<String, Object> earlier = createRequest();
        earlier.put("result", "NOK");
        earlier.put("sequence", 89999L);
        earlier.put("startedAt", "2026-12-22T09:59:00+09:00");
        earlier.put("endedAt", "2026-12-22T09:59:02+09:00");
        ingest(earlier).andExpect(status().isCreated());

        assertThat(incidentId(later)).isEqualTo(incidentId);
        assertThat(incidentId(earlier)).isEqualTo(incidentId);
        assertThat(count("SELECT COUNT(*) FROM incident WHERE machine_id = 'M01'")).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM alert WHERE incident_id = ?", incidentId)).isEqualTo(3);
        Map<String, Object> incident = jdbcTemplate.queryForMap("SELECT * FROM incident WHERE id = ?", incidentId);
        assertThat(incident.get("status")).isEqualTo("REVIEWED");
        assertThat(incident.get("version")).isEqualTo(5);
        assertThat(incident.get("first_at")).isEqualTo(jdbcTemplate.queryForMap(
                "SELECT ended_at FROM tightening_run WHERE event_id = ?", earlier.get("eventId")).get("ended_at"));
        assertThat(incident.get("last_at")).isEqualTo(jdbcTemplate.queryForMap(
                "SELECT ended_at FROM tightening_run WHERE event_id = ?", later.get("eventId")).get("ended_at"));
    }

    @Test
    void 기존_대응_건이_종료되면_새로운_대응_건을_생성한다() throws Exception {
        Map<String, Object> first = createRequest();
        first.put("result", "NOK");
        ingest(first).andExpect(status().isCreated());
        Long closedId = incidentId(first);
        jdbcTemplate.update("UPDATE incident SET status = 'CLOSED', closed_at = CURRENT_TIMESTAMP(6) WHERE id = ?",
                closedId);

        Map<String, Object> next = createRequest();
        next.put("result", "NOK");
        next.put("sequence", 90003L);
        ingest(next).andExpect(status().isCreated());

        assertThat(incidentId(next)).isNotEqualTo(closedId);
        assertThat(count("SELECT COUNT(*) FROM incident WHERE machine_id = 'M01' AND status = 'NEW'"))
                .isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM alert WHERE incident_id = ?", closedId)).isEqualTo(1);
    }

    @Test
    void 다른_설비의_경보는_별개의_대응_건에_연결한다() throws Exception {
        Map<String, Object> first = createRequest();
        first.put("result", "NOK");
        ingest(first).andExpect(status().isCreated());

        Map<String, Object> second = createRequest();
        second.put("machineId", "M02");
        second.put("result", "NOK");
        apiKey = apiKeyService.registerKey("M02");
        ingest(second).andExpect(status().isCreated());

        assertThat(incidentId(first)).isNotEqualTo(incidentId(second));
        assertThat(count("SELECT COUNT(*) FROM incident WHERE machine_id = 'M01'")).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM incident WHERE machine_id = 'M02'")).isEqualTo(1);
    }

    @Test
    void 동일_eventId의_내용이_다르면_409를_반환한다() throws Exception {
        Map<String, Object> request = createRequest();
        ingest(request).andExpect(status().isCreated());

        request.put("result", "NOK");

        ingest(request)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STATE_CONFLICT"));

        String result = jdbcTemplate.queryForObject(
                "SELECT result FROM tightening_run WHERE event_id = ?",
                String.class, request.get("eventId"));
        assertThat(result).isEqualTo("OK");
    }

    @Test
    void 같은_제품의_좌우_체결을_저장할_수_있다() throws Exception {
        Map<String, Object> left = createRequest();
        Map<String, Object> right = new LinkedHashMap<>(left);
        right.put("eventId", UUID.randomUUID().toString());
        right.put("sequence", 90002L);
        right.put("position", "R");

        ingest(left).andExpect(status().isCreated());
        ingest(right).andExpect(status().isCreated());

        assertThat(count(
                "SELECT COUNT(*) FROM product WHERE id = ?", left.get("productId")
        )).isEqualTo(1);
        assertThat(count(
                "SELECT COUNT(*) FROM tightening_run WHERE product_id = ?", left.get("productId")
        )).isEqualTo(2);
        assertThat(jdbcTemplate.queryForList(
                "SELECT position FROM tightening_run WHERE product_id = ? ORDER BY position",
                String.class, left.get("productId")
        )).containsExactly("L", "R");
    }

    @Test
    void 동일_설비의_sequence가_중복되면_409를_반환한다() throws Exception {
        Map<String, Object> first = createRequest();
        ingest(first).andExpect(status().isCreated());

        Map<String, Object> second = new LinkedHashMap<>(first);
        second.put("eventId", UUID.randomUUID().toString());
        second.put("position", "R");

        ingest(second).andExpect(status().isConflict());

        assertThat(count(
                "SELECT COUNT(*) FROM tightening_run WHERE product_id = ?", first.get("productId")
        )).isEqualTo(1);
    }

    @Test
    void 같은_제품의_동일_체결_위치는_중복_저장할_수_없다() throws Exception {
        Map<String, Object> request = createRequest();
        ingest(request).andExpect(status().isCreated());

        request.put("eventId", UUID.randomUUID().toString());
        request.put("sequence", 90002L);

        ingest(request).andExpect(status().isConflict());

        assertThat(count(
                "SELECT COUNT(*) FROM tightening_run WHERE product_id = ?", request.get("productId")
        )).isEqualTo(1);
    }

    @Test
    void 다른_설비의_체결_데이터를_전송하면_403을_반환한다() throws Exception {
        Map<String, Object> request = createRequest();
        request.put("machineId", "M02");

        ingest(request)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        assertThat(count(
                "SELECT COUNT(*) FROM tightening_run WHERE event_id = ?", request.get("eventId")
        )).isZero();
    }

    @Test
    void API_Key가_없으면_401을_반환한다() throws Exception {
        mockMvc.perform(post(PATH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(createRequest())))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void 등록되지_않은_API_Key이면_401을_반환한다() throws Exception {
        mockMvc.perform(post(PATH)
                        .header("X-API-Key", "unregistered-test-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(createRequest())))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void 종료_시각이_시작_시각보다_빠르면_400을_반환한다() throws Exception {
        Map<String, Object> request = createRequest();
        request.put("endedAt", "2026-12-22T09:00:00+09:00");

        ingest(request)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("endedAt"));

        assertThat(count(
                "SELECT COUNT(*) FROM tightening_run WHERE event_id = ?", request.get("eventId")
        )).isZero();
    }

    @Test
    void 체결_단계_번호가_중복되면_400을_반환한다() throws Exception {
        Map<String, Object> request = createRequest();
        request.put("steps", List.of(createStep(1), createStep(1)));

        ingest(request)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("steps"));
    }

    @Test
    void 시험_생산에_시험_세션_ID가_없으면_400을_반환한다() throws Exception {
        Map<String, Object> request = createRequest();
        request.put("mode", "TEST");

        ingest(request)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("testSessionId"));
    }

    @Test
    void 존재하지_않는_시험_세션의_체결_결과는_400을_반환한다() throws Exception {
        Map<String, Object> request = createRequest();
        request.put("mode", "TEST");
        request.put("testSessionId", "9999999");

        ingest(request)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("testSessionId"));
    }

    @Test
    void 정상_시험_세션의_체결_결과는_TEST로_저장한다() throws Exception {
        Long testSessionId = createTestSession();
        Map<String, Object> request = createRequest();
        request.put("mode", "TEST");
        request.put("testSessionId", testSessionId.toString());

        ingest(request).andExpect(status().isCreated());

        Map<String, Object> run = jdbcTemplate.queryForMap(
                "SELECT mode, test_session_id FROM tightening_run WHERE event_id = ?",
                request.get("eventId"));
        assertThat(run.get("mode")).isEqualTo("TEST");
        assertThat(((Number) run.get("test_session_id")).longValue())
                .isEqualTo(testSessionId.longValue());
    }

    @Test
    void NOK_데이터의_결측_측정값도_저장할_수_있다() throws Exception {
        Map<String, Object> request = createRequest();
        request.put("result", "NOK");
        request.put("finalTorqueNm", null);
        request.put("finalAngleDeg", null);

        Map<String, Object> step = new LinkedHashMap<>(createStep(1));
        step.put("result", "NOK");
        step.put("torqueNm", null);
        step.put("angleDeg", null);
        step.put("timeSec", null);
        request.put("steps", List.of(step));

        ingest(request).andExpect(status().isCreated());

        Map<String, Object> run = jdbcTemplate.queryForMap(
                "SELECT result, final_torque_nm, final_angle_deg FROM tightening_run WHERE event_id = ?",
                request.get("eventId"));
        assertThat(run.get("result")).isEqualTo("NOK");
        assertThat(run.get("final_torque_nm")).isNull();
        assertThat(run.get("final_angle_deg")).isNull();

        assertThat(spcStatus(request)).isEqualTo("NOT_EVALUATED");
        for (String metric : List.of("FINAL_TORQUE", "FINAL_ANGLE")) {
            Map<String, Object> item = evaluation(request, metric);
            assertThat(item.get("value")).isNull();
            assertThat(item.get("mr_value")).isNull();
            assertThat(item.get("i_signal")).isEqualTo("NOT_EVALUATED");
            assertThat(item.get("mr_signal")).isEqualTo("NOT_EVALUATED");
            assertThat(item.get("reason")).isEqualTo("측정값 결측");
        }
        assertThat(evaluation(request, "TOTAL_TIME").get("i_signal")).isEqualTo("NORMAL");
        assertAlert(request, "NOK");
        assertAlert(request, "NOT_EVALUATED", "FINAL_TORQUE", "FINAL_ANGLE");
        assertThat(count("SELECT COUNT(*) FROM alert WHERE incident_id = ?", incidentId(request))).isEqualTo(2);
        assertThat(count(
                "SELECT COUNT(*) FROM tightening_step WHERE run_id = ?", request.get("eventId")
        )).isEqualTo(1);
    }

    private String spcStatus(Map<String, Object> request) {
        return jdbcTemplate.queryForObject(
                "SELECT spc_status FROM tightening_run WHERE event_id = ?",
                String.class, request.get("eventId"));
    }

    private Long incidentId(Map<String, Object> request) {
        return jdbcTemplate.queryForObject(
                "SELECT DISTINCT incident_id FROM alert WHERE run_id = ?", Long.class, request.get("eventId"));
    }

    private void assertAlert(Map<String, Object> request, String type, String... metrics) {
        Map<String, Object> alert = jdbcTemplate.queryForMap(
                "SELECT metrics, occurred_at FROM alert WHERE run_id = ? AND type = ?", request.get("eventId"), type);
        assertThat(jsonMapper.readTree((String) alert.get("metrics")).toString())
                .isEqualTo(jsonMapper.writeValueAsString(List.of(metrics)));
        assertThat(alert.get("occurred_at")).isEqualTo(jdbcTemplate.queryForMap(
                "SELECT ended_at FROM tightening_run WHERE event_id = ?", request.get("eventId")).get("ended_at"));
    }

    private Map<String, Object> evaluation(Map<String, Object> request, String metric) {
        return jdbcTemplate.queryForMap(
                "SELECT * FROM spc_evaluation WHERE run_id = ? AND metric = ?",
                request.get("eventId"), metric);
    }

    private ResultActions ingest(Map<String, Object> request) throws Exception {
        return mockMvc.perform(post(PATH)
                .header("X-API-Key", apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(request)));
    }

    private int count(String sql, Object... args) {
        return jdbcTemplate.queryForObject(sql, Integer.class, args);
    }

    private Map<String, Object> createRequest() {
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("eventId", UUID.randomUUID().toString());
        request.put("machineId", "M01");
        request.put("productId", "P-" + UUID.randomUUID());
        request.put("sequence", 90001L);
        request.put("position", "L");
        request.put("mode", "PRODUCTION");
        request.put("startedAt", "2026-12-22T10:00:00+09:00");
        request.put("endedAt", "2026-12-22T10:00:02+09:00");
        request.put("result", "OK");
        request.put("finalTorqueNm", 1.406);
        request.put("finalAngleDeg", 110);
        request.put("totalTimeSec", 2.0);
        request.put("steps", List.of(createStep(1), createStep(2)));
        return request;
    }

    private Map<String, Object> createStep(int stepNo) {
        return Map.of(
                "stepNo", stepNo,
                "name", stepNo == 1 ? "Finding" : "Tightening",
                "result", "OK",
                "torqueNm", 1.406,
                "angleDeg", 110,
                "timeSec", 1.0
        );
    }

    private Long createTestSession() {
        String loginId = "ingest-test-" + UUID.randomUUID();
        jdbcTemplate.update(
                "INSERT INTO member (login_id, password_hash, name, role) VALUES (?, ?, ?, 'QUALITY')",
                loginId, "test-hash", "시험 담당자");
        Long memberId = jdbcTemplate.queryForObject(
                "SELECT id FROM member WHERE login_id = ?", Long.class, loginId);

        jdbcTemplate.update(
                "INSERT INTO incident (machine_id, first_at, last_at) VALUES ('M01', CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6))");
        Long incidentId = jdbcTemplate.queryForObject(
                "SELECT id FROM incident WHERE machine_id = 'M01' AND status = 'NEW'", Long.class);

        jdbcTemplate.update("""
                INSERT INTO test_session (machine_id, incident_id, requested_by, status, target_count)
                VALUES ('M01', ?, ?, 'RUNNING', 10)
                """, incidentId, memberId);
        return jdbcTemplate.queryForObject(
                "SELECT id FROM test_session WHERE incident_id = ?", Long.class, incidentId);
    }
}
