package com.lineye.lineye_be.machine.controller;

import com.lineye.lineye_be.TestcontainersConfiguration;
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
import java.util.List;
import java.util.Map;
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
class TestSessionQueryControllerTest {
    private static final String PATH = "/api/v1/machines/M01/test-sessions";
    private static final OffsetDateTime START = OffsetDateTime.parse("2026-12-22T10:00:00+09:00");
    private static final OffsetDateTime END = START.plusMinutes(1);

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private MemberMapper memberMapper;
    @Autowired private TokenService tokenService;
    @Autowired private ApiKeyService apiKeyService;
    @Autowired private JsonMapper jsonMapper;

    private Member quality;
    private String token;
    private long sequence;

    @BeforeEach
    void setUp() {
        quality = createMember(Role.QUALITY);
        token = tokenService.createAccessToken(quality);
        sequence = 1000;
    }

    @ParameterizedTest
    @EnumSource(Role.class)
    void 생산과_품질_담당자에게_프론트_계약대로_목록과_상세를_반환한다(Role role) throws Exception {
        Long incidentId = incident("M01", "REVIEWED");
        Long id = session("M01", incidentId, "RUNNING");
        String userToken = role == Role.QUALITY ? token : tokenService.createAccessToken(createMember(role));

        mockMvc.perform(get(PATH).header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(id.toString()))
                .andExpect(jsonPath("$.items[0].alertId").value(incidentId.toString()))
                .andExpect(jsonPath("$.items[0].status").value("RUNNING"))
                .andExpect(jsonPath("$.items[0].targetCount").value(2))
                .andExpect(jsonPath("$.items[0].completedCount").value(0))
                .andExpect(jsonPath("$.items[0].okCount").value(0))
                .andExpect(jsonPath("$.items[0].spcAbnormalCount").value(0))
                .andExpect(jsonPath("$.items[0].unevaluatedCount").value(0))
                .andExpect(jsonPath("$.items[0].startedAt").isString())
                .andExpect(jsonPath("$.items[0].endedAt").value(nullValue()))
                .andExpect(jsonPath("$.items[0].eligibleForResume").value(false))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.total").value(1));

        String body = mockMvc.perform(get(PATH + "/{id}", id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.session.id").value(id.toString()))
                .andExpect(jsonPath("$.session.alertId").value(incidentId.toString()))
                .andExpect(jsonPath("$.status").value("RUNNING"))
                .andExpect(jsonPath("$.checks").isEmpty())
                .andExpect(jsonPath("$.beforeAfter.finalTorqueNm.before").value(nullValue()))
                .andExpect(jsonPath("$.beforeAfter.finalTorqueNm.after").value(nullValue()))
                .andReturn().getResponse().getContentAsString();
        assertThat(OffsetDateTime.parse(jsonMapper.readTree(body).get("session").get("startedAt").asString()).toInstant())
                .isEqualTo(START.toInstant());
    }

    @Test
    void 설비와_대응건을_구분하고_생성시각과_ID_최신순으로_페이지를_조회한다() throws Exception {
        Long closedIncident = incident("M01", "CLOSED");
        Long currentIncident = incident("M01", "REVIEWED");
        Long first = session("M01", closedIncident, "PASSED");
        Long second = session("M01", currentIncident, "FAILED");
        Long third = session("M01", currentIncident, "CANCELLED");
        session("M02", incident("M02", "REVIEWED"), "PASSED");
        jdbcTemplate.update("UPDATE test_session SET created_at = ? WHERE id = ?", START.plusHours(1), first);

        search("page", "0", "size", "2")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].id").value(first.toString()))
                .andExpect(jsonPath("$.items[1].id").value(third.toString()))
                .andExpect(jsonPath("$.total").value(3));
        search("page", "1", "size", "2")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(second.toString()))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.total").value(3));
        search("page", "2", "size", "2")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.total").value(3));
        search("alertId", currentIncident.toString())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(third.toString()))
                .andExpect(jsonPath("$.total").value(2));
        search("alertId", Long.toString(Long.MAX_VALUE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void 해당_시험의_실제_체결만_집계한다() throws Exception {
        Long incidentId = incident("M01", "REVIEWED");
        Long id = session("M01", incidentId, "RUNNING");
        jdbcTemplate.update("UPDATE test_session SET target_count = 4 WHERE id = ?", id);
        run("M01", id, "OK", "NORMAL", START.plusSeconds(1), "1", "10", "1");
        run("M01", id, "NOK", "ABNORMAL", START.plusSeconds(2), "2", "20", "2");
        run("M01", id, "OK", "NOT_EVALUATED", START.plusSeconds(3), null, null, null);
        Long other = session("M01", incidentId, "FAILED");
        run("M01", other, "OK", "NORMAL", START, "99", "99", "99");
        run("M01", null, "OK", "NORMAL", START, "99", "99", "99");
        Long m02 = session("M02", incident("M02", "REVIEWED"), "RUNNING");
        run("M02", m02, "OK", "NORMAL", START, "99", "99", "99");

        detail(id)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.targetCount").value(4))
                .andExpect(jsonPath("$.completedCount").value(3))
                .andExpect(jsonPath("$.okCount").value(2))
                .andExpect(jsonPath("$.spcAbnormalCount").value(1))
                .andExpect(jsonPath("$.unevaluatedCount").value(1));
        search("size", "100")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[1].id").value(id.toString()))
                .andExpect(jsonPath("$.items[1].completedCount").value(3));
    }

    @ParameterizedTest
    @ValueSource(strings = {"PENDING", "RUNNING", "PASSED", "FAILED", "CANCELLED"})
    void 저장된_상태를_조회하며_조회에서_다시_판정하지_않는다(String status) throws Exception {
        Long id = session("M01", incident("M01", "REVIEWED"), status);
        detail(id).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(status))
                .andExpect(jsonPath("$.completedCount").value(0))
                .andExpect(jsonPath("$.checks").isEmpty());
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM test_session WHERE id = ?", String.class, id))
                .isEqualTo(status);
    }

    @Test
    void 저장된_checks를_반환하고_설비와_세션을_변경하지_않는다() throws Exception {
        Long id = session("M01", incident("M01", "REVIEWED"), "FAILED");
        String checks = jsonMapper.writeValueAsString(List.of(Map.of(
                "name", "저장된 검사", "passed", false, "detail", "기존 판정 사유")));
        jdbcTemplate.update("UPDATE test_session SET checks = ? WHERE id = ?", checks, id);
        jdbcTemplate.update("UPDATE machine SET last_seen_at = ? WHERE id = 'M01'", START);
        Map<String, Object> beforeSession = jdbcTemplate.queryForMap("SELECT * FROM test_session WHERE id = ?", id);
        Map<String, Object> beforeMachine = jdbcTemplate.queryForMap("SELECT * FROM machine WHERE id = 'M01'");

        for (int i = 0; i < 2; i++) {
            detail(id).andExpect(status().isOk())
                    .andExpect(jsonPath("$.checks.length()").value(1))
                    .andExpect(jsonPath("$.checks[0].name").value("저장된 검사"))
                    .andExpect(jsonPath("$.checks[0].passed").value(false))
                    .andExpect(jsonPath("$.checks[0].detail").value("기존 판정 사유"));
            search().andExpect(status().isOk());
        }
        assertThat(jdbcTemplate.queryForMap("SELECT * FROM test_session WHERE id = ?", id)).isEqualTo(beforeSession);
        assertThat(jdbcTemplate.queryForMap("SELECT * FROM machine WHERE id = 'M01'")).isEqualTo(beforeMachine);
    }

    @Test
    void 조치전은_시험시작전_최신_목표건수이며_조치후는_해당_시험만_평균낸다() throws Exception {
        Long incidentId = incident("M01", "REVIEWED");
        Long id = session("M01", incidentId, "PASSED");
        run("M01", null, "OK", "NORMAL", START.minusSeconds(30), "100", "1000", "100");
        run("M01", null, "OK", "NORMAL", START.minusSeconds(10), "1", "10", "1");
        run("M01", null, "NOK", "ABNORMAL", START.minusSeconds(5), "3", null, "3");
        run("M01", null, "OK", "NORMAL", START, "999", "999", "999");
        run("M01", null, "OK", "NORMAL", START.plusSeconds(10), "999", "999", "999");
        run("M02", null, "OK", "NORMAL", START.minusSeconds(1), "999", "999", "999");
        Long other = session("M01", incidentId, "FAILED");
        run("M01", other, "OK", "NORMAL", START.minusSeconds(1), "999", "999", "999");
        run("M01", id, "OK", "NORMAL", START.plusSeconds(1), "5", "20", "4");
        run("M01", id, "OK", "NORMAL", START.plusSeconds(2), "7", "40", "6");

        detail(id).andExpect(status().isOk())
                .andExpect(jsonPath("$.beforeAfter.finalTorqueNm.before").value(2))
                .andExpect(jsonPath("$.beforeAfter.finalTorqueNm.after").value(6))
                .andExpect(jsonPath("$.beforeAfter.finalAngleDeg.before").value(10))
                .andExpect(jsonPath("$.beforeAfter.finalAngleDeg.after").value(30))
                .andExpect(jsonPath("$.beforeAfter.totalTimeSec.before").value(2))
                .andExpect(jsonPath("$.beforeAfter.totalTimeSec.after").value(5));
    }

    @Test
    void 아직_시작하지_않은_시험은_생성시각_전의_생산과_비교한다() throws Exception {
        Long id = session("M01", incident("M01", "REVIEWED"), "PENDING");
        run("M01", null, "OK", "NORMAL", START.minusSeconds(2), "1", null, null);
        run("M01", null, "OK", "NORMAL", START.minusSeconds(1), "99", "99", "99");
        detail(id).andExpect(status().isOk())
                .andExpect(jsonPath("$.session.startedAt").value(nullValue()))
                .andExpect(jsonPath("$.beforeAfter.finalTorqueNm.before").value(1))
                .andExpect(jsonPath("$.beforeAfter.finalTorqueNm.after").value(nullValue()))
                .andExpect(jsonPath("$.beforeAfter.finalAngleDeg.before").value(nullValue()))
                .andExpect(jsonPath("$.beforeAfter.totalTimeSec.before").value(nullValue()));
    }

    @Test
    void 현재_통과한_마지막_시험만_재가동_근거가_되고_START도_허용된다() throws Exception {
        Long incidentId = incident("M01", "REVIEWED");
        Long old = session("M01", incidentId, "PASSED");
        Long latest = session("M01", incidentId, "PASSED");
        detail(old).andExpect(jsonPath("$.eligibleForResume").value(false));
        detail(latest).andExpect(status().isOk()).andExpect(jsonPath("$.eligibleForResume").value(true));
        search().andExpect(jsonPath("$.items[0].eligibleForResume").value(true))
                .andExpect(jsonPath("$.items[1].eligibleForResume").value(false));
        startCommand().andExpect(status().isAccepted());
        // START가 접수되어 대기 중이면 추가 START는 허용되지 않는다.
        detail(latest).andExpect(jsonPath("$.eligibleForResume").value(false));
    }

    @ParameterizedTest
    @ValueSource(strings = {"UNREVIEWED", "UNCONFIRMED", "NO_END", "OLDER_ALERT", "EQUAL_ALERT",
            "NEWER_FAILED", "ACTIVE_TEST", "PENDING_COMMAND", "RUNNING", "FAULT_STOPPED", "NEW_INCIDENT"})
    void 재가동을_막는_조건은_조회와_START_검증에서_일치한다(String condition) throws Exception {
        Long incidentId = incident("M01", "REVIEWED");
        Long id = session("M01", incidentId, "PASSED");
        switch (condition) {
            case "UNREVIEWED" -> jdbcTemplate.update("UPDATE incident SET status = 'SUBMITTED' WHERE id = ?", incidentId);
            case "UNCONFIRMED" -> jdbcTemplate.update("UPDATE test_session SET stop_confirmed = false WHERE id = ?", id);
            case "NO_END" -> jdbcTemplate.update("UPDATE test_session SET ended_at = NULL WHERE id = ?", id);
            case "OLDER_ALERT" -> jdbcTemplate.update("UPDATE incident SET last_at = ? WHERE id = ?", END.plusSeconds(1), incidentId);
            case "EQUAL_ALERT" -> jdbcTemplate.update("UPDATE incident SET last_at = ? WHERE id = ?", END, incidentId);
            case "NEWER_FAILED" -> session("M01", incidentId, "FAILED");
            case "ACTIVE_TEST" -> session("M01", incidentId, "PENDING");
            case "PENDING_COMMAND" -> jdbcTemplate.update("""
                    INSERT INTO machine_command (machine_id, requested_by, command, reason, requested_version)
                    VALUES ('M01', ?, 'START', '이미 대기 중', 0)
                    """, quality.getId());
            case "RUNNING", "FAULT_STOPPED" -> jdbcTemplate.update("UPDATE machine SET reported_state = ? WHERE id = 'M01'", condition);
            case "NEW_INCIDENT" -> {
                jdbcTemplate.update("UPDATE incident SET status = 'CLOSED' WHERE id = ?", incidentId);
                incident("M01", "REVIEWED");
            }
            default -> throw new IllegalArgumentException(condition);
        }
        detail(id).andExpect(status().isOk()).andExpect(jsonPath("$.eligibleForResume").value(false));
        search().andExpect(status().isOk()).andExpect(jsonPath("$.items[0].eligibleForResume").value(false));
        startCommand().andExpect(status().isConflict());
    }

    @Test
    void 종료된_대응건의_시험은_재가동_근거로_표시하지_않는다() throws Exception {
        Long id = session("M01", incident("M01", "CLOSED"), "PASSED");
        detail(id).andExpect(status().isOk()).andExpect(jsonPath("$.eligibleForResume").value(false));
        // 대응 건이 없을 때의 일반 START는 기존 규칙대로 허용한다.
        startCommand().andExpect(status().isAccepted());
    }

    @Test
    void 시험이_없으면_빈_목록과_전체건수_0을_반환한다() throws Exception {
        search().andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty()).andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void 없는_설비와_시험_및_다른_설비의_시험은_404다() throws Exception {
        Long id = session("M02", incident("M02", "REVIEWED"), "PASSED");
        for (String path : List.of("/api/v1/machines/M99/test-sessions",
                "/api/v1/machines/M99/test-sessions/" + id, PATH + "/" + id, PATH + "/" + Long.MAX_VALUE)) {
            mockMvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                    .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));
        }
    }

    @ParameterizedTest
    @CsvSource({"-1,0,0,20", "0,999,0,100", "2147483647,100,2147483647,100"})
    void 공통_페이지_규칙을_적용하고_큰_페이지도_오버플로하지_않는다(
            String page, String size, int expectedPage, int expectedSize) throws Exception {
        search("page", page, "size", size).andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(expectedPage))
                .andExpect(jsonPath("$.size").value(expectedSize))
                .andExpect(jsonPath("$.items").isEmpty());
    }

    @ParameterizedTest
    @CsvSource({"alertId,0", "alertId,-1", "alertId,abc", "page,abc", "size,abc"})
    void 잘못된_조회조건은_400이다(String key, String value) throws Exception {
        search(key, value).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }

    @Test
    void 잘못된_시험_ID_형식은_400이다() throws Exception {
        mockMvc.perform(get(PATH + "/abc").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "/1"})
    void 미인증_또는_설비키만으로는_조회할_수_없다(String suffix) throws Exception {
        mockMvc.perform(get(PATH + suffix)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(PATH + suffix).header("X-API-Key", apiKeyService.registerKey("M01")))
                .andExpect(status().isUnauthorized());
    }

    private ResultActions search(String... params) throws Exception {
        MockHttpServletRequestBuilder request = get(PATH).header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        for (int i = 0; i < params.length; i += 2) request.param(params[i], params[i + 1]);
        return mockMvc.perform(request);
    }

    private ResultActions detail(Long id) throws Exception {
        return mockMvc.perform(get(PATH + "/{id}", id).header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    private ResultActions startCommand() throws Exception {
        return mockMvc.perform(post("/api/v1/machines/M01/commands")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"command\":\"START\",\"reason\":\"조회와 재가동 규칙 검증\",\"version\":0}"));
    }

    private Member createMember(Role role) {
        String loginId = "session-query-" + role.name().toLowerCase();
        jdbcTemplate.update("INSERT INTO member (login_id, password_hash, name, role) VALUES (?, 'hash', '시험 조회', ?)",
                loginId, role.name());
        return memberMapper.findByLoginId(loginId).orElseThrow();
    }

    private Long incident(String machineId, String status) {
        jdbcTemplate.update("INSERT INTO incident (machine_id, status, first_at, last_at) VALUES (?, ?, ?, ?)",
                machineId, status, START.minusHours(2), START.minusHours(1));
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private Long session(String machineId, Long incidentId, String status) {
        boolean ended = !List.of("PENDING", "RUNNING").contains(status);
        jdbcTemplate.update("""
                INSERT INTO test_session (machine_id, incident_id, requested_by, status, target_count,
                                          started_at, ended_at, stop_confirmed, created_at)
                VALUES (?, ?, ?, ?, 2, ?, ?, ?, ?)
                """, machineId, incidentId, quality.getId(), status,
                "PENDING".equals(status) ? null : START, ended ? END : null, ended, START.minusSeconds(1));
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private void run(String machineId, Long sessionId, String result, String spcStatus, OffsetDateTime endedAt,
                     String torque, String angle, String time) {
        String id = UUID.randomUUID().toString();
        String mode = sessionId == null ? "PRODUCTION" : "TEST";
        jdbcTemplate.update("INSERT INTO product (id, machine_id, mode, test_session_id) VALUES (?, ?, ?, ?)",
                "P-" + id, machineId, mode, sessionId);
        jdbcTemplate.update("""
                INSERT INTO tightening_run (event_id, machine_id, product_id, sequence, position, mode, test_session_id,
                                            program_key, started_at, ended_at, result,
                                            final_torque_nm, final_angle_deg, total_time_sec, spc_status, payload_hash)
                VALUES (?, ?, ?, ?, 'L', ?, ?, 'S04_STANDARD', ?, ?, ?, ?, ?, ?, ?, 'query-test')
                """, id, machineId, "P-" + id, ++sequence, mode, sessionId, endedAt.minusSeconds(1), endedAt, result,
                decimal(torque), decimal(angle), decimal(time), spcStatus);
    }

    private BigDecimal decimal(String value) {
        return value == null ? null : new BigDecimal(value);
    }
}
