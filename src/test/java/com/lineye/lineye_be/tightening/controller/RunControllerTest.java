package com.lineye.lineye_be.tightening.controller;

import com.lineye.lineye_be.TestcontainersConfiguration;
import com.lineye.lineye_be.ingest.dto.StepRequest;
import com.lineye.lineye_be.ingest.dto.TighteningRunRequest;
import com.lineye.lineye_be.machine.service.ApiKeyService;
import com.lineye.lineye_be.member.dto.Member;
import com.lineye.lineye_be.member.dto.Role;
import com.lineye.lineye_be.member.mapper.MemberMapper;
import com.lineye.lineye_be.member.service.TokenService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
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
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class RunControllerTest {

    private static final String AT = "2026-12-22T10:00:02+09:00";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private MemberMapper memberMapper;

    @Autowired
    private TokenService tokenService;

    @Autowired
    private ApiKeyService apiKeyService;

    @Autowired
    private JsonMapper jsonMapper;

    private String qualityToken;

    @BeforeEach
    void setUp() {
        qualityToken = createToken(Role.QUALITY);
    }

    @ParameterizedTest
    @EnumSource(Role.class)
    void 생산과_품질_담당자가_M01_체결_결과만_조회한다(Role role) throws Exception {
        String id = insertRun("M01", 1, "L", AT);
        insertRun("M02", 1, "R", AT);
        String token = role == Role.QUALITY ? qualityToken : createToken(role);

        mockMvc.perform(get("/api/v1/runs")
                        .param("machineId", "M01")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].runId").value(id))
                .andExpect(jsonPath("$.items[0].machineId").value("M01"))
                .andExpect(jsonPath("$.items[0].productId").value("P-" + id))
                .andExpect(jsonPath("$.items[0].sequence").value(1))
                .andExpect(jsonPath("$.items[0].position").value("L"))
                .andExpect(jsonPath("$.items[0].mode").value("PRODUCTION"))
                .andExpect(jsonPath("$.items[0].result").value("OK"))
                .andExpect(jsonPath("$.items[0].finalTorqueNm").value(1.406))
                .andExpect(jsonPath("$.items[0].finalAngleDeg").value(110))
                .andExpect(jsonPath("$.items[0].totalTimeSec").value(2))
                .andExpect(jsonPath("$.items[0].startedAt").isString())
                .andExpect(jsonPath("$.items[0].endedAt").isString())
                .andExpect(jsonPath("$.items[0].receivedAt").isString())
                .andExpect(jsonPath("$.items[0].spcStatus").value("NOT_EVALUATED"))
                .andExpect(jsonPath("$.items[0].payloadHash").doesNotExist())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.total").value(1));
    }

    @Test
    void 설비에서_수집한_결과가_조회되고_중복_전송으로_목록이_늘지_않는다() throws Exception {
        String apiKey = apiKeyService.registerKey("M01");
        String id = UUID.randomUUID().toString();
        OffsetDateTime endedAt = OffsetDateTime.parse(AT);
        TighteningRunRequest request = new TighteningRunRequest(
                id, "M01", "P-" + id, 42L, "R", "PRODUCTION", null,
                endedAt.minusSeconds(2), endedAt, "OK",
                new BigDecimal("1.406"), new BigDecimal("110"), new BigDecimal("2"),
                List.of(new StepRequest(1, "Tightening", "OK",
                        new BigDecimal("1.406"), new BigDecimal("110"), new BigDecimal("2"))));

        for (int expectedStatus : List.of(201, 200)) {
            mockMvc.perform(post("/api/v1/ingest/runs")
                            .header("X-API-Key", apiKey)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(jsonMapper.writeValueAsString(request)))
                    .andExpect(status().is(expectedStatus));
        }

        String body = search("machineId", "M01")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].runId").value(id))
                .andExpect(jsonPath("$.items[0].sequence").value(42))
                .andExpect(jsonPath("$.items[0].position").value("R"))
                .andExpect(jsonPath("$.items[0].spcStatus").value("ABNORMAL"))
                .andReturn().getResponse().getContentAsString();
        var item = jsonMapper.readTree(body).get("items").get(0);
        assertThat(OffsetDateTime.parse(item.get("endedAt").asString()).toInstant())
                .isEqualTo(endedAt.toInstant());
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM tightening_step WHERE run_id = ?", Long.class, id)).isEqualTo(1);


        detail(id, qualityToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.run.spcStatus").value("ABNORMAL"))
                .andExpect(jsonPath("$.evaluations.length()").value(3))
                .andExpect(jsonPath("$.evaluations[*].metric").value(
                        contains("FINAL_TORQUE", "FINAL_ANGLE", "TOTAL_TIME")))
                .andExpect(jsonPath("$.evaluations[0].iSignal").value("NORMAL"))
                .andExpect(jsonPath("$.evaluations[1].iSignal").value("ABNORMAL"))
                .andExpect(jsonPath("$.evaluations[2].iSignal").value("ABNORMAL"))
                .andExpect(jsonPath("$.evaluations[*].mrSignal").value(
                        contains("NOT_EVALUATED", "NOT_EVALUATED", "NOT_EVALUATED")));
    }

    @Test
    void 최신순으로_페이지를_조회하고_total은_전체_조건의_개수다() throws Exception {
        String oldest = insertRun("M01", 1, "L", "2026-12-22T10:00:02+09:00");
        String middle = insertRun("M01", 2, "R", "2026-12-22T10:00:04+09:00");
        String newest = insertRun("M01", 3, "L", "2026-12-22T10:00:06+09:00");
        insertRun("M02", 1, "L", "2026-12-22T10:00:08+09:00");

        search("machineId", "M01", "page", "0", "size", "2")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].runId").value(newest))
                .andExpect(jsonPath("$.items[1].runId").value(middle))
                .andExpect(jsonPath("$.total").value(3));
        search("machineId", "M01", "page", "1", "size", "2")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].runId").value(oldest))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.total").value(3));
        search("machineId", "M01", "page", "2", "size", "2")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.total").value(3));
    }

    @Test
    void 같은_체결_시각은_runId_내림차순으로_정렬한다() throws Exception {
        String first = insertRun("M01", 1, "L", AT);
        String second = insertRun("M01", 2, "R", AT);
        List<String> expected = List.of(first, second).stream().sorted(Comparator.reverseOrder()).toList();

        search("machineId", "M01")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].runId").value(expected.get(0)))
                .andExpect(jsonPath("$.items[1].runId").value(expected.get(1)));
    }

    @Test
    void 기간은_체결_종료_시각의_from_이상_to_미만이다() throws Exception {
        String included = insertRun("M01", 1, "L", AT);
        insertRun("M01", 2, "R", "2026-12-22T10:00:04+09:00");

        search("machineId", "M01", "from", AT, "to", "2026-12-22T10:00:04+09:00")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].runId").value(included))
                .andExpect(jsonPath("$.total").value(1));
    }

    @Test
    void 위치_판정_SPC_조건을_조합해_조회한다() throws Exception {
        insertRun("M01", 1, "L", AT);
        String id = insertRun("M01", 2, "R", AT);
        jdbcTemplate.update("UPDATE tightening_run SET result = 'NOK', spc_status = 'ABNORMAL' WHERE event_id = ?", id);

        search("machineId", "M01", "position", "R", "result", "NOK", "spcStatus", "ABNORMAL")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].runId").value(id))
                .andExpect(jsonPath("$.total").value(1));
        search("machineId", "M01", "position", "L", "result", "NOK")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void 제품_ID와_작업_ID는_정확히_일치하는_결과를_조회한다() throws Exception {
        String id = insertRun("M01", 1, "L", AT);
        insertRun("M01", 2, "R", AT);

        search("productId", "P-" + id)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].runId").value(id))
                .andExpect(jsonPath("$.total").value(1));
        search("runId", id)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].runId").value(id))
                .andExpect(jsonPath("$.total").value(1));
        search("productId", "P-")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void TEST는_기본_목록에서_제외하고_mode로_별도_조회한다() throws Exception {
        String productionId = insertRun("M01", 1, "L", AT);
        Long sessionId = createTestSession();
        String testId = insertRun("M01", 2, "R", AT, sessionId);

        search("machineId", "M01")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].runId").value(productionId));
        search("machineId", "M01", "mode", "TEST")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].runId").value(testId))
                .andExpect(jsonPath("$.items[0].mode").value("TEST"))
                .andExpect(jsonPath("$.items[0].testSessionId").value(sessionId.toString()));
    }

    @Test
    void NOK_결측_측정값을_0으로_바꾸지_않고_null로_반환한다() throws Exception {
        String id = insertRun("M01", 1, "L", AT);
        jdbcTemplate.update("""
                UPDATE tightening_run
                SET result = 'NOK', final_torque_nm = NULL, final_angle_deg = NULL, total_time_sec = NULL
                WHERE event_id = ?
                """, id);

        search("machineId", "M01")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].result").value("NOK"))
                .andExpect(jsonPath("$.items[0].finalTorqueNm").value(nullValue()))
                .andExpect(jsonPath("$.items[0].finalAngleDeg").value(nullValue()))
                .andExpect(jsonPath("$.items[0].totalTimeSec").value(nullValue()));
    }

    @Test
    void 데이터가_없으면_빈_목록과_total_0을_반환한다() throws Exception {
        search("machineId", "M01")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.total").value(0));
    }

    @ParameterizedTest
    @CsvSource({"-1,0,0,20", "0,1000,0,100", "2147483647,100,2147483647,100"})
    void 페이지_기본값과_최대_크기를_적용하고_큰_페이지도_오버플로하지_않는다(
            String page, String size, int expectedPage, int expectedSize) throws Exception {
        search("machineId", "M01", "page", page, "size", size)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(expectedPage))
                .andExpect(jsonPath("$.size").value(expectedSize))
                .andExpect(jsonPath("$.items").isEmpty());
    }

    @ParameterizedTest
    @CsvSource({"position,X", "result,FAIL", "spcStatus,UNKNOWN", "mode,UNKNOWN",
            "from,not-a-date", "page,abc", "size,abc"})
    void 잘못된_조회_조건은_400을_반환한다(String key, String value) throws Exception {
        search(key, value)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"2026-12-22T10:00:02+09:00", "2026-12-22T10:00:01+09:00"})
    void 끝_시각이_시작_시각보다_늦지_않으면_400을_반환한다(String to) throws Exception {
        search("from", AT, "to", to)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("from"));
    }

    @Test
    void 로그인하지_않으면_401을_반환한다() throws Exception {
        mockMvc.perform(get("/api/v1/runs").param("machineId", "M01"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void 설비_API_Key는_사용자_JWT를_대신할_수_없다() throws Exception {
        String apiKey = apiKeyService.registerKey("M01");
        mockMvc.perform(get("/api/v1/runs").header("X-API-Key", apiKey))
                .andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @EnumSource(Role.class)
    void A06은_생산과_품질_담당자에게_체결_기본_정보를_반환한다(Role role) throws Exception {
        String id = insertRun("M01", 1, "L", AT);
        String token = role == Role.QUALITY ? qualityToken : createToken(role);

        String body = detail(id, token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.run.runId").value(id))
                .andExpect(jsonPath("$.run.machineId").value("M01"))
                .andExpect(jsonPath("$.run.productId").value("P-" + id))
                .andExpect(jsonPath("$.run.sequence").value(1))
                .andExpect(jsonPath("$.run.position").value("L"))
                .andExpect(jsonPath("$.run.mode").value("PRODUCTION"))
                .andExpect(jsonPath("$.run.testSessionId").value(nullValue()))
                .andExpect(jsonPath("$.run.result").value("OK"))
                .andExpect(jsonPath("$.run.spcStatus").value("NOT_EVALUATED"))
                .andExpect(jsonPath("$.run.finalTorqueNm").value(1.406))
                .andExpect(jsonPath("$.run.finalAngleDeg").value(110))
                .andExpect(jsonPath("$.run.totalTimeSec").value(2))
                .andExpect(jsonPath("$.run.startedAt").isString())
                .andExpect(jsonPath("$.run.endedAt").isString())
                .andExpect(jsonPath("$.run.receivedAt").isString())
                .andExpect(jsonPath("$.run.payloadHash").doesNotExist())
                .andExpect(jsonPath("$.steps").isArray())
                .andExpect(jsonPath("$.steps").isEmpty())
                .andExpect(jsonPath("$.evaluations").isArray())
                .andExpect(jsonPath("$.evaluations").isEmpty())
                .andExpect(jsonPath("$.alerts").isArray())
                .andExpect(jsonPath("$.alerts").isEmpty())
                .andReturn().getResponse().getContentAsString();

        var response = jsonMapper.readTree(body);
        assertThat(response.size()).isEqualTo(4);
        assertThat(OffsetDateTime.parse(response.get("run").get("endedAt").asString()).toInstant())
                .isEqualTo(OffsetDateTime.parse(AT).toInstant());

        String listBody = search("runId", id)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(response.get("run")).isEqualTo(jsonMapper.readTree(listBody).get("items").get(0));
    }

    @Test
    void A06은_수집한_체결_단계들을_순서대로_반환하고_결측값을_유지한다() throws Exception {
        String otherId = insertRun("M02", 1, "R", AT);
        jdbcTemplate.update("""
                INSERT INTO tightening_step (run_id, step_no, name, result, torque_nm)
                VALUES (?, 1, '다른 작업 단계', 'OK', 9.99)
                """, otherId);

        String apiKey = apiKeyService.registerKey("M01");
        String id = UUID.randomUUID().toString();
        OffsetDateTime endedAt = OffsetDateTime.parse(AT);
        TighteningRunRequest request = new TighteningRunRequest(
                id, "M01", "P-" + id, 42L, "R", "PRODUCTION", null,
                endedAt.minusSeconds(2), endedAt, "NOK", null, null, null,
                List.of(
                        new StepRequest(4, "Tightening", "NOK", null, null, null),
                        new StepRequest(2, "Thread forming", "OK", new BigDecimal("0.50"),
                                new BigDecimal("1401.5"), new BigDecimal("0.78")),
                        new StepRequest(1, "Finding", "OK", new BigDecimal("0.13"),
                                new BigDecimal("101"), new BigDecimal("0.11")),
                        new StepRequest(3, "Pre-tightening", "OK", new BigDecimal("0.72"),
                                new BigDecimal("192"), new BigDecimal("0.21"))
                ));

        mockMvc.perform(post("/api/v1/ingest/runs")
                        .header("X-API-Key", apiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)))
                .andExpect(status().isCreated());

        detail(id, qualityToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.run.runId").value(id))
                .andExpect(jsonPath("$.run.result").value("NOK"))
                .andExpect(jsonPath("$.run.finalTorqueNm").value(nullValue()))
                .andExpect(jsonPath("$.run.finalAngleDeg").value(nullValue()))
                .andExpect(jsonPath("$.run.totalTimeSec").value(nullValue()))
                .andExpect(jsonPath("$.steps.length()").value(4))
                .andExpect(jsonPath("$.steps[*].stepNo").value(contains(1, 2, 3, 4)))
                .andExpect(jsonPath("$.steps[0].name").value("Finding"))
                .andExpect(jsonPath("$.steps[0].result").value("OK"))
                .andExpect(jsonPath("$.steps[0].torqueNm").value(0.13))
                .andExpect(jsonPath("$.steps[0].angleDeg").value(101))
                .andExpect(jsonPath("$.steps[0].timeSec").value(0.11))
                .andExpect(jsonPath("$.steps[1].name").value("Thread forming"))
                .andExpect(jsonPath("$.steps[2].name").value("Pre-tightening"))
                .andExpect(jsonPath("$.steps[3].name").value("Tightening"))
                .andExpect(jsonPath("$.steps[3].result").value("NOK"))
                .andExpect(jsonPath("$.steps[3].torqueNm").value(nullValue()))
                .andExpect(jsonPath("$.steps[3].angleDeg").value(nullValue()))
                .andExpect(jsonPath("$.steps[3].timeSec").value(nullValue()))
                .andExpect(jsonPath("$.run.spcStatus").value("NOT_EVALUATED"))
                .andExpect(jsonPath("$.evaluations.length()").value(3))
                .andExpect(jsonPath("$.evaluations[*].iSignal").value(
                        contains("NOT_EVALUATED", "NOT_EVALUATED", "NOT_EVALUATED")))
                .andExpect(jsonPath("$.evaluations[*].mrSignal").value(
                        contains("NOT_EVALUATED", "NOT_EVALUATED", "NOT_EVALUATED")))
                .andExpect(jsonPath("$.alerts.length()").value(2))
                .andExpect(jsonPath("$.alerts[0].type").value("NOK"))
                .andExpect(jsonPath("$.alerts[0].runId").value(id))
                .andExpect(jsonPath("$.alerts[0].metrics").isEmpty())
                .andExpect(jsonPath("$.alerts[1].type").value("NOT_EVALUATED"))
                .andExpect(jsonPath("$.alerts[1].runId").value(id))
                .andExpect(jsonPath("$.alerts[1].metrics").value(
                        contains("FINAL_TORQUE", "FINAL_ANGLE", "TOTAL_TIME")));

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM tightening_step WHERE run_id = ?", Long.class, id)).isEqualTo(4);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT result FROM tightening_run WHERE event_id = ?", String.class, id)).isEqualTo("NOK");
    }

    @Test
    void A06은_해당_작업의_SPC_평가와_관련_경보만_정해진_순서로_반환한다() throws Exception {
        String id = insertRun("M01", 1, "L", AT);
        String otherId = insertRun("M01", 2, "R", AT);
        jdbcTemplate.update("""
                UPDATE tightening_run
                SET result = 'NOK', spc_status = 'ABNORMAL'
                WHERE event_id = ?
                """, id);

        jdbcTemplate.update("""
                INSERT INTO spc_baseline (program_key, position, metric, version,
                    sample_count, center_line, mr_mean, i_ucl, i_lcl, mr_ucl, sample_manifest)
                VALUES ('S04_STANDARD', 'L', 'FINAL_TORQUE', 1,
                    10, 1.40, 0.01, 1.43, 1.37, 0.04, '[]')
                """);
        Long baselineId = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);

        jdbcTemplate.update("""
                INSERT INTO spc_evaluation
                    (run_id, metric, baseline_id, value, mr_value, i_signal, mr_signal, reason)
                VALUES (?, 'TOTAL_TIME', NULL, NULL, NULL, 'NOT_EVALUATED', 'NOT_EVALUATED', '측정값 없음'),
                       (?, 'FINAL_TORQUE', ?, 1.45, 0.05, 'ABNORMAL', 'ABNORMAL', '관리한계 초과'),
                       (?, 'FINAL_ANGLE', NULL, 110, NULL, 'NORMAL', 'NOT_EVALUATED', NULL),
                       (?, 'FINAL_TORQUE', NULL, 1.406, NULL, 'NORMAL', 'NOT_EVALUATED', NULL)
                """, id, id, baselineId, id, otherId);

        OffsetDateTime occurredAt = OffsetDateTime.parse(AT);
        jdbcTemplate.update("""
                INSERT INTO incident (machine_id, first_at, last_at)
                VALUES ('M01', ?, ?)
                """, occurredAt, occurredAt.plusSeconds(1));
        Long incidentId = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);

        jdbcTemplate.update("""
                INSERT INTO alert (incident_id, run_id, type, metrics, occurred_at)
                VALUES (?, ?, 'SPC', JSON_ARRAY('TOTAL_TIME', 'FINAL_TORQUE'), ?)
                """, incidentId, id, occurredAt.plusSeconds(1));
        Long spcAlertId = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);

        jdbcTemplate.update("""
                INSERT INTO alert (incident_id, run_id, type, metrics, occurred_at)
                VALUES (?, ?, 'NOK', JSON_ARRAY(), ?)
                """, incidentId, id, occurredAt);
        Long nokAlertId = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);

        jdbcTemplate.update("""
                INSERT INTO alert (incident_id, run_id, type, metrics, occurred_at)
                VALUES (?, ?, 'NOK', JSON_ARRAY(), ?)
                """, incidentId, otherId, occurredAt);

        String body = detail(id, qualityToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.run.spcStatus").value("ABNORMAL"))
                .andExpect(jsonPath("$.evaluations.length()").value(3))
                .andExpect(jsonPath("$.evaluations[*].metric").value(
                        contains("FINAL_TORQUE", "FINAL_ANGLE", "TOTAL_TIME")))
                .andExpect(jsonPath("$.evaluations[0].baselineId").value(baselineId.toString()))
                .andExpect(jsonPath("$.evaluations[0].value").value(1.45))
                .andExpect(jsonPath("$.evaluations[0].mrValue").value(0.05))
                .andExpect(jsonPath("$.evaluations[0].iSignal").value("ABNORMAL"))
                .andExpect(jsonPath("$.evaluations[0].mrSignal").value("ABNORMAL"))
                .andExpect(jsonPath("$.evaluations[0].reason").value("관리한계 초과"))
                .andExpect(jsonPath("$.evaluations[1].baselineId").value(nullValue()))
                .andExpect(jsonPath("$.evaluations[1].value").value(110))
                .andExpect(jsonPath("$.evaluations[1].mrValue").value(nullValue()))
                .andExpect(jsonPath("$.evaluations[1].iSignal").value("NORMAL"))
                .andExpect(jsonPath("$.evaluations[2].value").value(nullValue()))
                .andExpect(jsonPath("$.evaluations[2].iSignal").value("NOT_EVALUATED"))
                .andExpect(jsonPath("$.evaluations[2].reason").value("측정값 없음"))
                .andExpect(jsonPath("$.alerts.length()").value(2))
                .andExpect(jsonPath("$.alerts[0].id").value(nokAlertId.toString()))
                .andExpect(jsonPath("$.alerts[0].incidentId").value(incidentId.toString()))
                .andExpect(jsonPath("$.alerts[0].runId").value(id))
                .andExpect(jsonPath("$.alerts[0].type").value("NOK"))
                .andExpect(jsonPath("$.alerts[0].metrics").isArray())
                .andExpect(jsonPath("$.alerts[0].metrics").isEmpty())
                .andExpect(jsonPath("$.alerts[1].id").value(spcAlertId.toString()))
                .andExpect(jsonPath("$.alerts[1].incidentId").value(incidentId.toString()))
                .andExpect(jsonPath("$.alerts[1].runId").value(id))
                .andExpect(jsonPath("$.alerts[1].type").value("SPC"))
                .andExpect(jsonPath("$.alerts[1].metrics").value(contains("TOTAL_TIME", "FINAL_TORQUE")))
                .andReturn().getResponse().getContentAsString();

        var alerts = jsonMapper.readTree(body).get("alerts");
        assertThat(OffsetDateTime.parse(alerts.get(0).get("occurredAt").asString()).toInstant())
                .isEqualTo(occurredAt.toInstant());
        assertThat(OffsetDateTime.parse(alerts.get(1).get("occurredAt").asString()).toInstant())
                .isEqualTo(occurredAt.plusSeconds(1).toInstant());
    }

    @Test
    void A06은_시험_가동의_체결_작업과_세션_ID도_조회한다() throws Exception {
        Long sessionId = createTestSession();
        String id = insertRun("M01", 1, "R", AT, sessionId);

        detail(id, qualityToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.run.runId").value(id))
                .andExpect(jsonPath("$.run.mode").value("TEST"))
                .andExpect(jsonPath("$.run.testSessionId").value(sessionId.toString()))
                .andExpect(jsonPath("$.run.position").value("R"));
    }

    @Test
    void A06은_존재하지_않는_작업_ID에_404를_반환한다() throws Exception {
        insertRun("M01", 1, "L", AT);

        detail(UUID.randomUUID().toString(), qualityToken)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void A06은_회원_JWT가_없는_요청에_401을_반환한다() throws Exception {
        String id = insertRun("M01", 1, "L", AT);
        String apiKey = apiKeyService.registerKey("M01");

        mockMvc.perform(get("/api/v1/runs/{id}", id))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        mockMvc.perform(get("/api/v1/runs/{id}", id)
                        .header("X-API-Key", apiKey))
                .andExpect(status().isUnauthorized());
    }

    private ResultActions detail(String runId, String token) throws Exception {
        return mockMvc.perform(get("/api/v1/runs/{id}", runId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    private ResultActions search(String... params) throws Exception {
        MockHttpServletRequestBuilder request = get("/api/v1/runs")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + qualityToken);
        for (int i = 0; i < params.length; i += 2) {
            request.param(params[i], params[i + 1]);
        }
        return mockMvc.perform(request);
    }

    private String insertRun(String machineId, long sequence, String position, String endedAt) {
        return insertRun(machineId, sequence, position, endedAt, null);
    }

    private String insertRun(String machineId, long sequence, String position, String endedAt, Long sessionId) {
        String id = UUID.randomUUID().toString();
        String mode = sessionId == null ? "PRODUCTION" : "TEST";
        jdbcTemplate.update("INSERT INTO product (id, machine_id, mode, test_session_id) VALUES (?, ?, ?, ?)",
                "P-" + id, machineId, mode, sessionId);
        OffsetDateTime end = OffsetDateTime.parse(endedAt);
        jdbcTemplate.update("""
                INSERT INTO tightening_run (
                    event_id, machine_id, product_id, sequence, position, mode, test_session_id,
                    program_key, started_at, ended_at, result,
                    final_torque_nm, final_angle_deg, total_time_sec, spc_status, payload_hash
                ) VALUES (?, ?, ?, ?, ?, ?, ?, 'S04_STANDARD', ?, ?, 'OK',
                          1.406, 110, 2, 'NOT_EVALUATED', 'test-hash')
                """, id, machineId, "P-" + id, sequence, position, mode, sessionId, end.minusSeconds(2), end);
        return id;
    }

    private Long createTestSession() {
        Member quality = memberMapper.findByLoginId("run-query-quality").orElseThrow();
        jdbcTemplate.update("""
                INSERT INTO incident (machine_id, first_at, last_at)
                VALUES ('M01', CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6))
                """);
        Long incidentId = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        jdbcTemplate.update("""
                INSERT INTO test_session (machine_id, incident_id, requested_by)
                VALUES ('M01', ?, ?)
                """, incidentId, quality.getId());
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private String createToken(Role role) {
        String loginId = "run-query-" + role.name().toLowerCase();
        jdbcTemplate.update(
                "INSERT INTO member (login_id, password_hash, name, role) VALUES (?, ?, ?, ?)",
                loginId, "test-hash", "체결 조회 테스트", role.name());
        return tokenService.createAccessToken(memberMapper.findByLoginId(loginId).orElseThrow());
    }
}
