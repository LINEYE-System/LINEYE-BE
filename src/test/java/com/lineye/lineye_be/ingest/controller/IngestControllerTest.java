package com.lineye.lineye_be.ingest.controller;

import com.lineye.lineye_be.TestcontainersConfiguration;
import com.lineye.lineye_be.machine.service.ApiKeyService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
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
        assertThat(run.get("spc_status")).isEqualTo("NOT_EVALUATED");
        assertThat((String) run.get("payload_hash")).hasSize(64);
        assertThat((BigDecimal) run.get("final_torque_nm"))
                .isEqualByComparingTo("1.406");

        assertThat(jdbcTemplate.queryForMap(
                "SELECT last_seen_at FROM machine WHERE id = 'M01'"
        ).get("last_seen_at")).isNotNull();
    }

    @Test
    void 동일한_체결_결과를_재전송하면_200을_반환한다() throws Exception {
        Map<String, Object> request = createRequest();

        ingest(request).andExpect(status().isCreated());
        ingest(request)
                .andExpect(status().isOk())
                .andExpect(content().string(""));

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
        assertThat(count(
                "SELECT COUNT(*) FROM tightening_step WHERE run_id = ?", request.get("eventId")
        )).isEqualTo(1);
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
