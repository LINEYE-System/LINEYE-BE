package com.lineye.lineye_be.machine.controller;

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
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TestSessionControllerTest {

    private static final String MACHINE_ID = "M01";
    private static final String POLL_PATH = "/api/v1/ingest/commands";
    private static final OffsetDateTime TEST_STARTED = OffsetDateTime.parse("2026-12-22T10:00:00+09:00");
    private static final OffsetDateTime TEST_STOPPED = TEST_STARTED.plusMinutes(1);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JsonMapper jsonMapper;

    @Autowired
    private ApiKeyService apiKeyService;

    @Autowired
    private MemberMapper memberMapper;

    @Autowired
    private TokenService tokenService;

    private String qualityToken;
    private String apiKey;
    private Long incidentId;

    @BeforeEach
    void setUp() {
        Member member = new Member();
        member.setLoginId("test-session-" + UUID.randomUUID());
        member.setPasswordHash("hash");
        member.setName("시험 가동 테스트");
        memberMapper.insert(member);
        jdbcTemplate.update("UPDATE member SET role = 'QUALITY' WHERE id = ?", member.getId());
        member.setRole(Role.QUALITY);
        qualityToken = tokenService.createAccessToken(member);
        apiKey = apiKeyService.registerKey(MACHINE_ID);
    }

    @Test
    void 기본_10건_시험_가동을_완료하고_실제_정지_ACK_이후에만_START할_수_있다() throws Exception {
        createIncident("REVIEWED");
        command("START", 0, null).andExpect(status().isConflict());
        Trial trial = createTrial(0, null);
        assertSession(trial, "PENDING", false);
        assertThat(session(trial).get("target_count")).isEqualTo(10);
        mockMvc.perform(get("/api/v1/machines/M01/test-sessions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + qualityToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(trial.sessionId().toString()))
                .andExpect(jsonPath("$.items[0].status").value("PENDING"));

        poll().andExpect(status().isOk())
                .andExpect(jsonPath("$.pendingCommands[0].commandId").value(trial.commandId()))
                .andExpect(jsonPath("$.pendingCommands[0].command").value("TEST"))
                .andExpect(jsonPath("$.pendingCommands[0].testSessionId").value(trial.sessionId().toString()))
                .andExpect(jsonPath("$.pendingCommands[0].targetCount").value(10));

        ack(trial.commandId(), "APPLIED", "RUNNING", TEST_STARTED, null)
                .andExpect(status().isBadRequest());
        applyTest(trial);
        applyTest(trial);
        assertSession(trial, "RUNNING", false);
        assertMachine("TEST_RUNNING", 1);

        for (int index = 0; index < 9; index++) {
            ingest(normalRun(trial, index)).andExpect(status().isCreated());
        }
        poll().andExpect(jsonPath("$.pendingCommands").isEmpty());
        assertThat(countRuns(trial)).isEqualTo(9);
        mockMvc.perform(get("/api/v1/machines/M01/test-sessions/{id}", trial.sessionId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + qualityToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RUNNING"))
                .andExpect(jsonPath("$.completedCount").value(9))
                .andExpect(jsonPath("$.checks").isEmpty())
                .andExpect(jsonPath("$.eligibleForResume").value(false));

        TighteningRunRequest last = normalRun(trial, 9);
        ingest(last).andExpect(status().isCreated());
        ingest(last).andExpect(status().isOk());
        assertThat(countRuns(trial)).isEqualTo(10);
        assertSession(trial, "RUNNING", false);
        assertMachine("TEST_RUNNING", 1);
        command("START", 1, null).andExpect(status().isConflict());

        String stopId = pendingStop(trial);
        // 실제 설비는 시험 수량을 채우면 자체 정지하므로 STOP이 이미 정지됨으로 실패할 수 있다.
        ack(stopId, "FAILED", "STOPPED", TEST_STOPPED, "이미 중단된 설비입니다.")
                .andExpect(status().isOk());
        ack(stopId, "FAILED", "STOPPED", TEST_STOPPED, "이미 중단된 설비입니다.")
                .andExpect(status().isOk());

        assertSession(trial, "PASSED", true);
        assertMachine("STOPPED", 2);
        assertThat(session(trial).get("ended_at")).isNotNull();
        assertThat(jsonMapper.readTree((String) session(trial).get("checks")).size()).isEqualTo(5);
        mockMvc.perform(get("/api/v1/machines/M01/test-sessions/{id}", trial.sessionId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + qualityToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.session.alertId").value(incidentId.toString()))
                .andExpect(jsonPath("$.status").value("PASSED"))
                .andExpect(jsonPath("$.completedCount").value(10))
                .andExpect(jsonPath("$.okCount").value(10))
                .andExpect(jsonPath("$.checks.length()").value(5))
                .andExpect(jsonPath("$.eligibleForResume").value(true));
        ingest(last).andExpect(status().isOk());
        ingest(normalRun(trial, 10)).andExpect(status().isConflict());
        assertThat(countRuns(trial)).isEqualTo(10);
        poll().andExpect(jsonPath("$.pendingCommands").isEmpty());

        String response = command("START", 2, null).andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();
        String startId = jsonMapper.readTree(response).get("commandId").asString();
        ack(startId, "APPLIED", "RUNNING", TEST_STOPPED.plusSeconds(1), null).andExpect(status().isOk());
        assertMachine("RUNNING", 3);
    }

    @ParameterizedTest
    @CsvSource({"NOK,1.406", "OK,1.420", "OK,"})
    void NOK_SPC이상_미평가_중_하나라도_발생하면_시험에_실패한다(String result, String torque) throws Exception {
        createIncident("REVIEWED");
        Trial trial = createTrial(0, 2);
        applyTest(trial);
        ingest(run(trial, 0, result, torque)).andExpect(status().isCreated());
        ingest(normalRun(trial, 1)).andExpect(status().isCreated());

        ack(pendingStop(trial), "APPLIED", "STOPPED", TEST_STOPPED, null).andExpect(status().isOk());
        assertSession(trial, "FAILED", true);
        assertMachine("STOPPED", 2);
        command("START", 2, null).andExpect(status().isConflict());
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM product WHERE test_session_id = ? AND status <> 'WAITING'",
                Integer.class, trial.sessionId())).isZero();
        createTrial(2, 2);
    }

    @Test
    void 조기_STOP은_시험을_취소하며_늦게_도착한_데이터로_통과하지_않는다() throws Exception {
        createIncident("REVIEWED");
        Trial trial = createTrial(0, 2);
        applyTest(trial);
        ingest(normalRun(trial, 0)).andExpect(status().isCreated());
        String body = command("STOP", 1, null).andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();
        String stopId = jsonMapper.readTree(body).get("commandId").asString();
        assertThat(pendingStop(trial)).isEqualTo(stopId);
        ack(stopId, "APPLIED", "STOPPED", TEST_STOPPED, null).andExpect(status().isOk());

        assertSession(trial, "CANCELLED", true);
        ingest(normalRun(trial, 1)).andExpect(status().isCreated());
        assertThat(countRuns(trial)).isEqualTo(2);
        assertSession(trial, "CANCELLED", true);
        command("START", 2, null).andExpect(status().isConflict());
    }

    @Test
    void TEST_ACK보다_체결_데이터가_먼저_도착해도_ACK_후_정지_명령을_생성한다() throws Exception {
        createIncident("REVIEWED");
        Trial trial = createTrial(0, 2);
        ingest(normalRun(trial, 0)).andExpect(status().isCreated());
        ingest(normalRun(trial, 1)).andExpect(status().isCreated());
        assertSession(trial, "PENDING", false);
        poll().andExpect(jsonPath("$.pendingCommands[0].command").value("TEST"));

        applyTest(trial);
        assertSession(trial, "RUNNING", false);
        ack(pendingStop(trial), "APPLIED", "STOPPED", TEST_STOPPED, null).andExpect(status().isOk());
        assertSession(trial, "PASSED", true);
    }

    @Test
    void 정지가_확인되지_않으면_모든_체결이_정상이어도_시험에_실패한다() throws Exception {
        createIncident("REVIEWED");
        Trial trial = createTrial(0, 2);
        applyTest(trial);
        ingest(normalRun(trial, 0)).andExpect(status().isCreated());
        ingest(normalRun(trial, 1)).andExpect(status().isCreated());

        ack(pendingStop(trial), "FAILED", "TEST_RUNNING", TEST_STOPPED, "정지 실패")
                .andExpect(status().isOk());
        assertSession(trial, "FAILED", false);
        assertMachine("TEST_RUNNING", 2);
        command("START", 2, null).andExpect(status().isConflict());
    }

    @Test
    void TEST_명령_실패는_세션을_실패_처리하고_새로운_시험을_요청할_수_있다() throws Exception {
        createIncident("REVIEWED");
        Trial trial = createTrial(0, 2);
        ack(trial.commandId(), "FAILED", "STOPPED", TEST_STARTED, "시험 시작 실패")
                .andExpect(status().isOk());
        assertSession(trial, "FAILED", false);
        command("START", 1, null).andExpect(status().isConflict());
        createTrial(1, 2);
    }

    @Test
    void 대응_건이_없으면_TEST를_거부한다() throws Exception {
        command("TEST", 0, null).andExpect(status().isConflict());
    }

    @Test
    void 조치_보고_승인_전에는_TEST를_거부한다() throws Exception {
        createIncident("NEW");
        command("TEST", 0, null).andExpect(status().isConflict());
    }

    @Test
    void 가동_중인_설비의_TEST는_거부한다() throws Exception {
        createIncident("REVIEWED");
        jdbcTemplate.update("UPDATE machine SET reported_state = 'RUNNING' WHERE id = 'M01'");
        command("TEST", 0, 2).andExpect(status().isConflict());
    }

    @Test
    void 홀수_목표와_중복_시험을_거부하고_이상_정지된_설비도_시험할_수_있다() throws Exception {
        createIncident("REVIEWED");
        jdbcTemplate.update("UPDATE machine SET reported_state = 'FAULT_STOPPED' WHERE id = 'M01'");
        command("TEST", 0, 3).andExpect(status().isBadRequest());
        Trial trial = createTrial(0, 2);
        command("TEST", 0, 2).andExpect(status().isConflict());
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM test_session WHERE incident_id = ?",
                Integer.class, incidentId)).isEqualTo(1);
        applyTest(trial);
        command("TEST", 1, 2).andExpect(status().isConflict());
    }

    @Test
    void 마지막_시험이_실패하거나_통과_후_새_경보가_발생하면_START를_거부한다() throws Exception {
        createIncident("REVIEWED");
        Trial first = createTrial(0, 2);
        applyTest(first);
        ingest(normalRun(first, 0)).andExpect(status().isCreated());
        ingest(normalRun(first, 1)).andExpect(status().isCreated());
        ack(pendingStop(first), "APPLIED", "STOPPED", TEST_STOPPED, null).andExpect(status().isOk());
        assertSession(first, "PASSED", true);

        jdbcTemplate.update("UPDATE incident SET last_at = '2026-12-22 10:02:00+09:00' WHERE id = ?", incidentId);
        command("START", 2, null).andExpect(status().isConflict());
        jdbcTemplate.update("UPDATE incident SET last_at = '2026-12-22 09:59:00+09:00' WHERE id = ?", incidentId);
        Trial second = createTrial(2, 2);
        ack(second.commandId(), "FAILED", "STOPPED", TEST_STOPPED.plusMinutes(1), "시험 시작 실패")
                .andExpect(status().isOk());
        assertSession(second, "FAILED", false);
        command("START", 3, null).andExpect(status().isConflict());
    }

    private void createIncident(String status) {
        jdbcTemplate.update("""
                INSERT INTO incident (machine_id, status, first_at, last_at)
                VALUES ('M01', ?, '2026-12-22 09:59:00+09:00', '2026-12-22 09:59:00+09:00')
                """, status);
        incidentId = jdbcTemplate.queryForObject("SELECT id FROM incident WHERE machine_id = 'M01'", Long.class);
    }

    private Trial createTrial(int version, Integer targetCount) throws Exception {
        String body = command("TEST", version, targetCount).andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn().getResponse().getContentAsString();
        var response = jsonMapper.readTree(body);
        Trial trial = new Trial(response.get("commandId").asString(), Long.valueOf(response.get("testSessionId").asString()));
        assertThat(session(trial).get("incident_id")).isEqualTo(incidentId);
        return trial;
    }

    private ResultActions command(String command, int version, Integer targetCount) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("command", command);
        body.put("reason", "시험 가동 테스트");
        body.put("version", version);
        if (targetCount != null) {
            body.put("targetCount", targetCount);
        }
        return mockMvc.perform(post("/api/v1/machines/{id}/commands", MACHINE_ID)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + qualityToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(body)));
    }

    private void applyTest(Trial trial) throws Exception {
        ack(trial.commandId(), "APPLIED", "TEST_RUNNING", TEST_STARTED, null).andExpect(status().isOk());
    }

    private ResultActions poll() throws Exception {
        return mockMvc.perform(get(POLL_PATH).servletPath(POLL_PATH)
                .param("machineId", MACHINE_ID).header("X-API-Key", apiKey));
    }

    private String pendingStop(Trial trial) throws Exception {
        String body = poll().andExpect(status().isOk())
                .andExpect(jsonPath("$.pendingCommands.length()").value(1))
                .andExpect(jsonPath("$.pendingCommands[0].command").value("STOP"))
                .andReturn().getResponse().getContentAsString();
        String commandId = jsonMapper.readTree(body).get("pendingCommands").get(0).get("commandId").asString();
        assertThat(jdbcTemplate.queryForObject("SELECT test_session_id FROM machine_command WHERE id = ?",
                Long.class, Long.valueOf(commandId))).isEqualTo(trial.sessionId());
        return commandId;
    }

    private ResultActions ack(String commandId, String status, String state, OffsetDateTime at, String reason) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", status);
        body.put("reportedState", state);
        body.put("reportedAt", at.toString());
        body.put("reason", reason);
        return mockMvc.perform(post(POLL_PATH + "/{id}/ack", commandId).header("X-API-Key", apiKey)
                .contentType(MediaType.APPLICATION_JSON).content(jsonMapper.writeValueAsString(body)));
    }

    private TighteningRunRequest normalRun(Trial trial, int index) {
        return run(trial, index, "OK", index % 2 == 0 ? "1.406" : "1.414");
    }

    private TighteningRunRequest run(Trial trial, int index, String result, String torque) {
        boolean left = index % 2 == 0;
        BigDecimal value = torque == null ? null : new BigDecimal(torque);
        BigDecimal angle = new BigDecimal(left ? "110" : "73");
        BigDecimal time = new BigDecimal(left ? "2" : "1.72");
        OffsetDateTime endedAt = TEST_STARTED.plusSeconds(3L * (index + 1));
        return new TighteningRunRequest(UUID.randomUUID().toString(), MACHINE_ID,
                "TEST-" + trial.sessionId() + "-" + index / 2, 90001L + index,
                left ? "L" : "R", "TEST", trial.sessionId(), endedAt.minusSeconds(2), endedAt,
                result, value, angle, time, List.of(new StepRequest(1, "Tightening", result, value, angle, time)));
    }

    private ResultActions ingest(TighteningRunRequest request) throws Exception {
        return mockMvc.perform(post("/api/v1/ingest/runs").header("X-API-Key", apiKey)
                .contentType(MediaType.APPLICATION_JSON).content(jsonMapper.writeValueAsString(request)));
    }

    private Map<String, Object> session(Trial trial) {
        return jdbcTemplate.queryForMap("SELECT * FROM test_session WHERE id = ?", trial.sessionId());
    }

    private void assertSession(Trial trial, String status, boolean stopConfirmed) {
        Map<String, Object> session = session(trial);
        assertThat(session.get("status")).isEqualTo(status);
        assertThat(session.get("stop_confirmed")).isEqualTo(stopConfirmed);
    }

    private int countRuns(Trial trial) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM tightening_run WHERE test_session_id = ?",
                Integer.class, trial.sessionId());
    }

    private void assertMachine(String state, int version) {
        Map<String, Object> machine = jdbcTemplate.queryForMap(
                "SELECT reported_state, version FROM machine WHERE id = ?", MACHINE_ID);
        assertThat(machine.get("reported_state")).isEqualTo(state);
        assertThat(machine.get("version")).isEqualTo(version);
    }

    private record Trial(String commandId, Long sessionId) {
    }
}
