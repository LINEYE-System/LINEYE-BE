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
                .andReturn().getResponse().getContentAsString();
        var item = jsonMapper.readTree(body).get("items").get(0);
        assertThat(OffsetDateTime.parse(item.get("endedAt").asString()).toInstant())
                .isEqualTo(endedAt.toInstant());
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM tightening_step WHERE run_id = ?", Long.class, id)).isEqualTo(1);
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
