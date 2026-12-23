package com.lineye.lineye_be.spc.controller;

import com.lineye.lineye_be.TestcontainersConfiguration;
import com.lineye.lineye_be.ingest.dto.StepRequest;
import com.lineye.lineye_be.ingest.dto.TighteningRunRequest;
import com.lineye.lineye_be.machine.service.ApiKeyService;
import com.lineye.lineye_be.member.dto.Role;
import com.lineye.lineye_be.member.mapper.MemberMapper;
import com.lineye.lineye_be.member.service.TokenService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SpcControllerTest {

    private static final String PATH = "/api/v1/machines/{id}/spc";
    private static final OffsetDateTime AT = OffsetDateTime.parse("2026-12-23T10:00:00+09:00");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ApiKeyService apiKeyService;

    @Autowired
    private MemberMapper memberMapper;

    @Autowired
    private TokenService tokenService;

    @Autowired
    private JsonMapper jsonMapper;

    private String qualityToken;
    private String m01ApiKey;

    @BeforeEach
    void setUp() {
        qualityToken = createToken(Role.QUALITY);
        m01ApiKey = apiKeyService.registerKey("M01");
    }

    @ParameterizedTest
    @EnumSource(Role.class)
    void 생산과_품질_담당자는_현재_관리한계와_빈_목록을_조회한다(Role role) throws Exception {
        String token = role == Role.QUALITY ? qualityToken : createToken(role);

        chart("M01", token, "L", "FINAL_TORQUE")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.baseline.version").value("B02"))
                .andExpect(jsonPath("$.baseline.cl").value(1.404600))
                .andExpect(jsonPath("$.baseline.ucl").value(1.415780))
                .andExpect(jsonPath("$.baseline.lcl").value(1.393420))
                .andExpect(jsonPath("$.baseline.mrUcl").value(0.013731))
                .andExpect(jsonPath("$.baseline.mrLcl").value(0))
                .andExpect(jsonPath("$.points").isArray())
                .andExpect(jsonPath("$.points").isEmpty())
                .andExpect(jsonPath("$.evaluatedCount").value(0));
    }

    @Test
    void 실제_A00_평가값과_정상_이상_미평가_신호를_그대로_조회한다() throws Exception {
        String first = ingest("M01", m01ApiKey, 1, "L", "PRODUCTION", null,
                "1.400", "99.325", "1.84");
        ingestRight(2);
        String second = ingest("M01", m01ApiKey, 3, "L", "PRODUCTION", null,
                "1.405", "99.325", "1.84");
        ingestRight(4);
        String abnormal = ingest("M01", m01ApiKey, 5, "L", "PRODUCTION", null,
                "1.420", "99.325", "1.84");
        ingestRight(6);
        String missing = ingest("M01", m01ApiKey, 7, "L", "PRODUCTION", null,
                null, "99.325", "1.84");

        chart("M01", qualityToken, "L", "FINAL_TORQUE")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.points[*].runId").value(contains(first, second, abnormal, missing)))
                .andExpect(jsonPath("$.points[0].value").value(1.400))
                .andExpect(jsonPath("$.points[0].iSignal").value(false))
                .andExpect(jsonPath("$.points[0].mr").value(nullValue()))
                .andExpect(jsonPath("$.points[0].mrSignal").value(nullValue()))
                .andExpect(jsonPath("$.points[1].value").value(1.405))
                .andExpect(jsonPath("$.points[1].mr").value(0.005))
                .andExpect(jsonPath("$.points[1].iSignal").value(false))
                .andExpect(jsonPath("$.points[1].mrSignal").value(false))
                .andExpect(jsonPath("$.points[2].value").value(1.420))
                .andExpect(jsonPath("$.points[2].mr").value(0.015))
                .andExpect(jsonPath("$.points[2].iSignal").value(true))
                .andExpect(jsonPath("$.points[2].mrSignal").value(true))
                .andExpect(jsonPath("$.points[3].value").value(nullValue()))
                .andExpect(jsonPath("$.points[3].mr").value(nullValue()))
                .andExpect(jsonPath("$.points[3].iSignal").value(nullValue()))
                .andExpect(jsonPath("$.points[3].mrSignal").value(nullValue()))
                .andExpect(jsonPath("$.evaluatedCount").value(3));

        chart("M01", qualityToken, "L", "FINAL_TORQUE", "limit", "2")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.points[*].runId").value(contains(abnormal, missing)))
                .andExpect(jsonPath("$.evaluatedCount").value(1));

        chart("M01", qualityToken, "L", "FINAL_TORQUE",
                "from", AT.plusSeconds(3).toString(), "to", AT.plusSeconds(7).toString())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.points[*].runId").value(contains(second, abnormal)))
                .andExpect(jsonPath("$.evaluatedCount").value(2));
    }

    @Test
    void 설비_위치_측정_항목_생산_모드별로_데이터를_분리하고_이전_기준은_제외한다() throws Exception {
        String production = ingest("M01", m01ApiKey, 1, "L", "PRODUCTION", null,
                "1.400", "99.325", "1.84");
        String right = ingestRight(2);
        Long sessionId = createTestSession();
        String test = ingest("M01", m01ApiKey, 3, "L", "TEST", sessionId,
                "1.405", "100", "1.84");
        String otherMachine = ingest("M02", apiKeyService.registerKey("M02"), 1, "L",
                "PRODUCTION", null, "1.402", "99.325", "1.84");
        insertOldBaselinePoint();

        chart("M01", qualityToken, "L", "FINAL_TORQUE")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.baseline.version").value("B02"))
                .andExpect(jsonPath("$.points[*].runId").value(contains(production)));

        chart("M01", qualityToken, "L", "FINAL_TORQUE", "mode", "TEST")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.points[*].runId").value(contains(test)));

        chart("M01", qualityToken, "R", "FINAL_TORQUE")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.baseline.cl").value(1.403743))
                .andExpect(jsonPath("$.points[*].runId").value(contains(right)));

        chart("M01", qualityToken, "L", "FINAL_ANGLE")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.baseline.cl").value(99.325))
                .andExpect(jsonPath("$.points[*].runId").value(contains(production)))
                .andExpect(jsonPath("$.points[0].value").value(99.325));

        chart("M01", qualityToken, "L", "TOTAL_TIME")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.baseline.cl").value(1.84))
                .andExpect(jsonPath("$.points[*].runId").value(contains(production)))
                .andExpect(jsonPath("$.points[0].value").value(1.84));

        chart("M02", qualityToken, "L", "FINAL_TORQUE")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.points[*].runId").value(contains(otherMachine)));
    }

    @Test
    void 기준값이_없는_설비의_관리도는_빈_목록을_반환한다() throws Exception {
        jdbcTemplate.update("UPDATE machine SET program_key = 'NO_BASELINE' WHERE id = 'M01'");

        chart("M01", qualityToken, "L", "FINAL_TORQUE")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.baseline").value(nullValue()))
                .andExpect(jsonPath("$.points").isEmpty())
                .andExpect(jsonPath("$.evaluatedCount").value(0));
    }

    @Test
    void 등록되지_않은_설비는_404를_반환한다() throws Exception {
        chart("M99", qualityToken, "L", "FINAL_TORQUE")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void 미인증_요청과_설비_API_Key_요청은_401을_반환한다() throws Exception {
        mockMvc.perform(get(PATH, "M01")
                        .param("position", "L").param("metric", "FINAL_TORQUE"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get(PATH, "M01")
                        .param("position", "L").param("metric", "FINAL_TORQUE")
                        .header("X-API-Key", m01ApiKey))
                .andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @CsvSource({
            "position,X",
            "metric,UNKNOWN",
            "mode,UNKNOWN",
            "limit,0",
            "limit,1001",
            "limit,abc",
            "from,not-a-date"
    })
    void 잘못된_관리도_조회_조건은_400을_반환한다(String key, String value) throws Exception {
        Map<String, String> params = new LinkedHashMap<>();
        params.put("position", "L");
        params.put("metric", "FINAL_TORQUE");
        params.put(key, value);

        MockHttpServletRequestBuilder request = get(PATH, "M01")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + qualityToken);
        params.forEach(request::param);
        mockMvc.perform(request)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }

    @Test
    void 위치나_측정_항목이_누락되면_400을_반환한다() throws Exception {
        mockMvc.perform(get(PATH, "M01")
                        .param("metric", "FINAL_TORQUE")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + qualityToken))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get(PATH, "M01")
                        .param("position", "L")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + qualityToken))
                .andExpect(status().isBadRequest());
    }

    @Test
    void 종료_시각이_시작_시각보다_늦지_않으면_400을_반환한다() throws Exception {
        chart("M01", qualityToken, "L", "FINAL_TORQUE",
                "from", AT.toString(), "to", AT.toString())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }

    private ResultActions chart(
            String machineId, String token, String position, String metric, String... params
    ) throws Exception {
        MockHttpServletRequestBuilder request = get(PATH, machineId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .param("position", position)
                .param("metric", metric);

        for (int i = 0; i < params.length; i += 2) {
            request.param(params[i], params[i + 1]);
        }
        return mockMvc.perform(request);
    }

    private String ingestRight(long sequence) throws Exception {
        return ingest("M01", m01ApiKey, sequence, "R", "PRODUCTION", null,
                "1.403", "74", "1.72");
    }

    private String ingest(
            String machineId, String key, long sequence, String position, String mode,
            Long testSessionId, String torque, String angle, String time
    ) throws Exception {
        String runId = UUID.randomUUID().toString();
        OffsetDateTime endedAt = AT.plusSeconds(sequence);
        BigDecimal torqueValue = torque == null ? null : new BigDecimal(torque);
        BigDecimal angleValue = new BigDecimal(angle);
        BigDecimal timeValue = new BigDecimal(time);
        TighteningRunRequest request = new TighteningRunRequest(
                runId, machineId, "P-" + runId, sequence, position, mode, testSessionId,
                endedAt.minusSeconds(1), endedAt, "OK", torqueValue, angleValue, timeValue,
                List.of(new StepRequest(1, "Tightening", "OK", torqueValue, angleValue, timeValue))
        );

        mockMvc.perform(post("/api/v1/ingest/runs")
                        .header("X-API-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)))
                .andExpect(status().isCreated());

        return runId;
    }

    private void insertOldBaselinePoint() {
        jdbcTemplate.update("""
                INSERT INTO spc_baseline (program_key, position, metric, version, sample_count,
                    center_line, mr_mean, i_ucl, i_lcl, mr_ucl, sample_manifest)
                VALUES ('S04_STANDARD', 'L', 'FINAL_TORQUE', 1, 10,
                    1.40, 0.01, 1.43, 1.37, 0.03, 'test')
                """);
        Long baselineId = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        String runId = UUID.randomUUID().toString();
        String productId = "P-" + runId;
        jdbcTemplate.update("INSERT INTO product (id, machine_id) VALUES (?, 'M01')", productId);
        jdbcTemplate.update("""
                INSERT INTO tightening_run (event_id, machine_id, product_id, sequence, position, mode,
                    program_key, started_at, ended_at, result, final_torque_nm, spc_status, payload_hash)
                VALUES (?, 'M01', ?, 5, 'L', 'PRODUCTION', 'S04_STANDARD', ?, ?, 'OK', 1.41, 'NORMAL', 'test')
                """, runId, productId, AT.plusSeconds(4), AT.plusSeconds(5));
        jdbcTemplate.update("""
                INSERT INTO spc_evaluation (run_id, metric, baseline_id, value, i_signal, mr_signal)
                VALUES (?, 'FINAL_TORQUE', ?, 1.41, 'NORMAL', 'NOT_EVALUATED')
                """, runId, baselineId);
    }

    private Long createTestSession() {
        jdbcTemplate.update("""
                INSERT INTO member (login_id, password_hash, name, role)
                VALUES (?, 'test-hash', '품질 담당자', 'QUALITY')
                """, UUID.randomUUID().toString());
        Long memberId = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        jdbcTemplate.update("""
                INSERT INTO incident (machine_id, first_at, last_at)
                VALUES ('M01', ?, ?)
                """, AT, AT);
        Long incidentId = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        jdbcTemplate.update("""
                INSERT INTO test_session (machine_id, incident_id, requested_by, status)
                VALUES ('M01', ?, ?, 'RUNNING')
                """, incidentId, memberId);

        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private String createToken(Role role) {
        String loginId = "spc-chart-" + role.name().toLowerCase();
        jdbcTemplate.update("""
                INSERT INTO member (login_id, password_hash, name, role)
                VALUES (?, 'test-hash', 'SPC 조회 담당자', ?)
                """, loginId, role.name());
        return tokenService.createAccessToken(memberMapper.findByLoginId(loginId).orElseThrow());
    }
}
