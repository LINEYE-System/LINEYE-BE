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
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MachineCommandControllerTest {

    private static final String COMMANDS_PATH = "/api/v1/ingest/commands";
    private static final String START_AT = "2026-12-22T10:00:00+09:00";
    private static final String STOP_AT = "2026-12-22T10:01:00+09:00";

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

    private Member quality;
    private String qualityToken;
    private String productionToken;
    private String m01ApiKey;
    private String m02ApiKey;

    @BeforeEach
    void setUp() {
        quality = createMember("command-quality", Role.QUALITY);
        qualityToken = tokenService.createAccessToken(quality);
        productionToken = tokenService.createAccessToken(
                createMember("command-production", Role.PRODUCTION));
        m01ApiKey = apiKeyService.registerKey("M01");
        m02ApiKey = apiKeyService.registerKey("M02");
    }

    @Test
    void START와_STOP_명령을_조회하고_ACK_수신_후_설비_상태를_변경한다() throws Exception {
        String startId = createSuccessfulCommand("M01", "START", 0);

        assertThat(commandStatus(startId)).isEqualTo("PENDING");
        assertThat(machineState("M01")).isEqualTo("STOPPED");
        assertThat(machineVersion("M01")).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT requested_by FROM machine_command WHERE id = ?",
                Long.class, Long.valueOf(startId)
        )).isEqualTo(quality.getId());

        poll("M01", m01ApiKey)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pendingCommands.length()").value(1))
                .andExpect(jsonPath("$.pendingCommands[0].commandId").value(startId))
                .andExpect(jsonPath("$.pendingCommands[0].command").value("START"));

        // 조회만으로 명령을 완료 처리하지 않는다.
        poll("M01", m01ApiKey)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pendingCommands[0].commandId").value(startId));
        assertThat(commandStatus(startId)).isEqualTo("PENDING");
        assertThat(jdbcTemplate.queryForMap(
                "SELECT last_seen_at FROM machine WHERE id = 'M01'"
        ).get("last_seen_at")).isNotNull();

        ack(startId, m01ApiKey, ackBody("APPLIED", "RUNNING", START_AT, null))
                .andExpect(status().isOk())
                .andExpect(content().string(""));

        assertThat(commandStatus(startId)).isEqualTo("APPLIED");
        assertThat(machineState("M01")).isEqualTo("RUNNING");
        assertThat(machineVersion("M01")).isEqualTo(1);
        poll("M01", m01ApiKey)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pendingCommands").isEmpty());

        String stopId = createSuccessfulCommand("M01", "STOP", 1);
        assertThat(machineState("M01")).isEqualTo("RUNNING");

        poll("M01", m01ApiKey)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pendingCommands[0].commandId").value(stopId))
                .andExpect(jsonPath("$.pendingCommands[0].command").value("STOP"));

        ack(stopId, m01ApiKey, ackBody("APPLIED", "STOPPED", STOP_AT, null))
                .andExpect(status().isOk());

        assertThat(commandStatus(stopId)).isEqualTo("APPLIED");
        assertThat(machineState("M01")).isEqualTo("STOPPED");
        assertThat(machineVersion("M01")).isEqualTo(2);
        poll("M01", m01ApiKey)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pendingCommands").isEmpty());
    }

    @Test
    void 설비별로_자신의_대기_명령만_조회한다() throws Exception {
        String m01Command = createSuccessfulCommand("M01", "START", 0);
        String m02Command = createSuccessfulCommand("M02", "START", 0);

        poll("M01", m01ApiKey)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pendingCommands.length()").value(1))
                .andExpect(jsonPath("$.pendingCommands[0].commandId").value(m01Command));

        poll("M02", m02ApiKey)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pendingCommands.length()").value(1))
                .andExpect(jsonPath("$.pendingCommands[0].commandId").value(m02Command));

        poll("M02", m01ApiKey)
                .andExpect(status().isForbidden());
    }

    @Test
    void 대기_중인_명령이_있으면_추가_명령은_409를_반환한다() throws Exception {
        createSuccessfulCommand("M01", "START", 0);

        createCommand("M01", "START", 0, qualityToken)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STATE_CONFLICT"));

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM machine_command WHERE machine_id = 'M01'",
                Integer.class
        )).isEqualTo(1);
    }

    @Test
    void 설비_version이_다르면_409를_반환한다() throws Exception {
        createCommand("M01", "START", 1, qualityToken)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("VERSION_CONFLICT"));
    }

    @Test
    void 정지된_설비의_STOP_명령은_409를_반환한다() throws Exception {
        createCommand("M01", "STOP", 0, qualityToken)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STATE_CONFLICT"));
    }

    @Test
    void 가동_중인_설비의_START_명령은_409를_반환한다() throws Exception {
        jdbcTemplate.update("UPDATE machine SET reported_state = 'RUNNING' WHERE id = 'M01'");

        createCommand("M01", "START", 0, qualityToken)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STATE_CONFLICT"));
    }

    @Test
    void 생산_담당자는_제어_명령을_등록할_수_없다() throws Exception {
        createCommand("M01", "START", 0, productionToken)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void 회원_인증_없이_명령을_등록하면_401을_반환한다() throws Exception {
        mockMvc.perform(post("/api/v1/machines/M01/commands")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(commandBody("START", 0)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void 존재하지_않는_설비의_명령은_404를_반환한다() throws Exception {
        createCommand("M99", "START", 0, qualityToken)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"TEST", "RESUME", "UNKNOWN"})
    void 지원하지_않는_명령은_400을_반환한다(String command) throws Exception {
        createCommand("M01", command, 0, qualityToken)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }

    @Test
    void 동일한_ACK를_재전송하면_설비_version을_다시_증가시키지_않는다() throws Exception {
        String commandId = createSuccessfulCommand("M01", "START", 0);
        Map<String, Object> body = ackBody("APPLIED", "RUNNING", START_AT, null);

        ack(commandId, m01ApiKey, body).andExpect(status().isOk());
        ack(commandId, m01ApiKey, body)
                .andExpect(status().isOk())
                .andExpect(content().string(""));

        assertThat(commandStatus(commandId)).isEqualTo("APPLIED");
        assertThat(machineVersion("M01")).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT ack_hash FROM machine_command WHERE id = ?",
                String.class, Long.valueOf(commandId)
        )).hasSize(64);
    }

    @Test
    void 기존_ACK와_내용이_다르면_409를_반환한다() throws Exception {
        String commandId = createSuccessfulCommand("M01", "START", 0);

        ack(commandId, m01ApiKey, ackBody("APPLIED", "RUNNING", START_AT, null))
                .andExpect(status().isOk());

        ack(commandId, m01ApiKey, ackBody("FAILED", "STOPPED", STOP_AT, "다른 처리 결과"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STATE_CONFLICT"));

        assertThat(commandStatus(commandId)).isEqualTo("APPLIED");
        assertThat(machineState("M01")).isEqualTo("RUNNING");
        assertThat(machineVersion("M01")).isEqualTo(1);
    }

    @Test
    void 다른_설비의_명령에_ACK하면_403을_반환한다() throws Exception {
        String commandId = createSuccessfulCommand("M01", "START", 0);

        ack(commandId, m02ApiKey, ackBody("APPLIED", "RUNNING", START_AT, null))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        assertThat(commandStatus(commandId)).isEqualTo("PENDING");
        assertThat(machineState("M01")).isEqualTo("STOPPED");
    }

    @Test
    void API_Key_없이_ACK를_전송하면_401을_반환한다() throws Exception {
        String commandId = createSuccessfulCommand("M01", "START", 0);

        mockMvc.perform(post(COMMANDS_PATH + "/{id}/ack", commandId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(
                                ackBody("APPLIED", "RUNNING", START_AT, null))))
                .andExpect(status().isUnauthorized());

        assertThat(commandStatus(commandId)).isEqualTo("PENDING");
    }

    @Test
    void 존재하지_않는_명령의_ACK는_404를_반환한다() throws Exception {
        ack("999999999", m01ApiKey, ackBody("APPLIED", "RUNNING", START_AT, null))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void 명령과_적용된_설비_상태가_다르면_400을_반환한다() throws Exception {
        String commandId = createSuccessfulCommand("M01", "START", 0);

        ack(commandId, m01ApiKey, ackBody("APPLIED", "STOPPED", START_AT, null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("reportedState"));

        assertThat(commandStatus(commandId)).isEqualTo("PENDING");
        assertThat(machineVersion("M01")).isZero();
    }

    @Test
    void 실패_사유가_없는_FAILED_ACK는_400을_반환한다() throws Exception {
        String commandId = createSuccessfulCommand("M01", "START", 0);

        ack(commandId, m01ApiKey, ackBody("FAILED", "STOPPED", START_AT, null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("reason"));

        assertThat(commandStatus(commandId)).isEqualTo("PENDING");
    }

    @Test
    void 실패_사유와_실제_설비_보고_상태를_저장한다() throws Exception {
        String commandId = createSuccessfulCommand("M01", "START", 0);

        // 백엔드는 정지 상태였지만 실제 설비는 이미 가동 중이어서 START를 거절한 상황.
        ack(commandId, m01ApiKey, ackBody("FAILED", "RUNNING", START_AT, "이미 가동 중"))
                .andExpect(status().isOk());

        assertThat(commandStatus(commandId)).isEqualTo("FAILED");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT failure_reason FROM machine_command WHERE id = ?",
                String.class, Long.valueOf(commandId)
        )).isEqualTo("이미 가동 중");
        assertThat(machineState("M01")).isEqualTo("RUNNING");
        assertThat(machineVersion("M01")).isEqualTo(1);
    }

    @Test
    void 과거_보고_시각의_ACK는_최신_설비_상태를_덮어쓰지_않는다() throws Exception {
        jdbcTemplate.update("""
                UPDATE machine
                SET reported_at = '2026-12-22 12:00:00', version = 3
                WHERE id = 'M01'
                """);
        String commandId = createSuccessfulCommand("M01", "START", 3);

        ack(commandId, m01ApiKey, ackBody("APPLIED", "RUNNING", START_AT, null))
                .andExpect(status().isOk());

        assertThat(commandStatus(commandId)).isEqualTo("APPLIED");
        assertThat(machineState("M01")).isEqualTo("STOPPED");
        assertThat(machineVersion("M01")).isEqualTo(3);
    }

    @Test
    void A37은_생산과_품질_담당자에게_대기_명령을_반환한다() throws Exception {
        String commandId = createSuccessfulCommand("M01", "START", 0);
        OffsetDateTime requestedAt = jdbcTemplate.queryForObject(
                "SELECT requested_at FROM machine_command WHERE id = ?",
                (rs, rowNum) -> rs.getObject(1, OffsetDateTime.class), Long.valueOf(commandId));
        Object lastSeenAt = jdbcTemplate.queryForMap(
                "SELECT last_seen_at FROM machine WHERE id = 'M01'").get("last_seen_at");

        for (String token : new String[]{qualityToken, productionToken}) {
            String body = commandDetail("M01", commandId, token)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.commandId").value(commandId))
                    .andExpect(jsonPath("$.command").value("START"))
                    .andExpect(jsonPath("$.status").value("PENDING"))
                    .andExpect(jsonPath("$.ackAt").value(nullValue()))
                    .andExpect(jsonPath("$.reportedState").value(nullValue()))
                    .andExpect(jsonPath("$.failureReason").value(nullValue()))
                    .andReturn().getResponse().getContentAsString();

            var response = jsonMapper.readTree(body);
            assertThat(response.size()).isEqualTo(7);
            assertThat(OffsetDateTime.parse(response.get("requestedAt").asString()).toInstant())
                    .isEqualTo(requestedAt.toInstant());
        }

        assertThat(commandStatus(commandId)).isEqualTo("PENDING");
        assertThat(machineState("M01")).isEqualTo("STOPPED");
        assertThat(machineVersion("M01")).isZero();
        assertThat(jdbcTemplate.queryForMap(
                "SELECT last_seen_at FROM machine WHERE id = 'M01'").get("last_seen_at"))
                .isEqualTo(lastSeenAt);
    }

    @Test
    void A37은_ACK_이후_적용_상태와_해당_명령의_보고_상태를_반환한다() throws Exception {
        String startId = createSuccessfulCommand("M01", "START", 0);
        commandDetail("M01", startId, qualityToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"));

        ack(startId, m01ApiKey, ackBody("APPLIED", "RUNNING", START_AT, null))
                .andExpect(status().isOk());

        String stopId = createSuccessfulCommand("M01", "STOP", 1);
        ack(stopId, m01ApiKey, ackBody("APPLIED", "STOPPED", STOP_AT, null))
                .andExpect(status().isOk());
        assertThat(machineState("M01")).isEqualTo("STOPPED");

        String body = commandDetail("M01", startId, qualityToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.commandId").value(startId))
                .andExpect(jsonPath("$.command").value("START"))
                .andExpect(jsonPath("$.status").value("APPLIED"))
                .andExpect(jsonPath("$.reportedState").value("RUNNING"))
                .andExpect(jsonPath("$.failureReason").value(nullValue()))
                .andReturn().getResponse().getContentAsString();

        OffsetDateTime storedAckAt = jdbcTemplate.queryForObject(
                "SELECT ack_at FROM machine_command WHERE id = ?",
                (rs, rowNum) -> rs.getObject(1, OffsetDateTime.class), Long.valueOf(startId));
        assertThat(OffsetDateTime.parse(jsonMapper.readTree(body).get("ackAt").asString()).toInstant())
                .isEqualTo(storedAckAt.toInstant());

        commandDetail("M01", stopId, productionToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.command").value("STOP"))
                .andExpect(jsonPath("$.status").value("APPLIED"))
                .andExpect(jsonPath("$.reportedState").value("STOPPED"));
    }

    @Test
    void A37은_실패한_명령의_ACK_시각과_실패_사유를_반환한다() throws Exception {
        String commandId = createSuccessfulCommand("M01", "START", 0);

        ack(commandId, m01ApiKey, ackBody("FAILED", "RUNNING", START_AT, "이미 가동 중"))
                .andExpect(status().isOk());

        commandDetail("M01", commandId, productionToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.commandId").value(commandId))
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.ackAt").isNotEmpty())
                .andExpect(jsonPath("$.reportedState").value("RUNNING"))
                .andExpect(jsonPath("$.failureReason").value("이미 가동 중"));
    }

    @Test
    void A37은_DB에_저장된_시간_초과_상태를_반환한다() throws Exception {
        String commandId = createSuccessfulCommand("M01", "START", 0);
        jdbcTemplate.update("UPDATE machine_command SET status = 'TIMED_OUT' WHERE id = ?",
                Long.valueOf(commandId));

        commandDetail("M01", commandId, qualityToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.commandId").value(commandId))
                .andExpect(jsonPath("$.status").value("TIMED_OUT"))
                .andExpect(jsonPath("$.ackAt").value(nullValue()));
    }

    @Test
    void A37은_설비가_일치하지_않거나_존재하지_않는_명령에_404를_반환한다() throws Exception {
        String commandId = createSuccessfulCommand("M01", "START", 0);

        commandDetail("M02", commandId, qualityToken)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));

        commandDetail("M99", commandId, productionToken)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));

        commandDetail("M01", "999999999", qualityToken)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void A37은_잘못된_명령_ID에_400을_반환한다() throws Exception {
        commandDetail("M01", "invalid", qualityToken)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }

    @Test
    void A37은_회원_JWT가_없는_요청에_401을_반환한다() throws Exception {
        String commandId = createSuccessfulCommand("M01", "START", 0);

        mockMvc.perform(get("/api/v1/machines/{id}/commands/{commandId}", "M01", commandId))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        mockMvc.perform(get("/api/v1/machines/{id}/commands/{commandId}", "M01", commandId)
                        .header("X-API-Key", m01ApiKey))
                .andExpect(status().isUnauthorized());
    }

    private ResultActions commandDetail(String machineId, String commandId, String token)
            throws Exception {
        return mockMvc.perform(get("/api/v1/machines/{id}/commands/{commandId}", machineId, commandId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    private String createSuccessfulCommand(String machineId, String command, int version) throws Exception {
        String responseBody = createCommand(machineId, command, version, qualityToken)
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn().getResponse().getContentAsString();
        return jsonMapper.readTree(responseBody).get("commandId").asString();
    }

    private ResultActions createCommand(String machineId, String command, int version, String token)
            throws Exception {
        return mockMvc.perform(post("/api/v1/machines/{id}/commands", machineId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(commandBody(command, version)));
    }

    private String commandBody(String command, int version) {
        return jsonMapper.writeValueAsString(Map.of(
                "command", command, "reason", "설비 제어 테스트", "version", version));
    }

    private ResultActions poll(String machineId, String apiKey) throws Exception {
        return mockMvc.perform(get(COMMANDS_PATH)
                .servletPath(COMMANDS_PATH)
                .param("machineId", machineId)
                .header("X-API-Key", apiKey));
    }

    private ResultActions ack(String commandId, String apiKey, Map<String, Object> body) throws Exception {
        return mockMvc.perform(post(COMMANDS_PATH + "/{id}/ack", commandId)
                .header("X-API-Key", apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(body)));
    }

    private Map<String, Object> ackBody(String status, String reportedState, String reportedAt, String reason) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", status);
        body.put("reportedState", reportedState);
        body.put("reportedAt", reportedAt);
        body.put("reason", reason);
        return body;
    }

    private Member createMember(String loginId, Role role) {
        jdbcTemplate.update(
                "INSERT INTO member (login_id, password_hash, name, role) VALUES (?, ?, ?, ?)",
                loginId, "test-hash", "설비 제어 테스트", role.name());
        return memberMapper.findByLoginId(loginId).orElseThrow();
    }

    private String commandStatus(String commandId) {
        return jdbcTemplate.queryForObject(
                "SELECT status FROM machine_command WHERE id = ?",
                String.class, Long.valueOf(commandId));
    }

    private String machineState(String machineId) {
        return jdbcTemplate.queryForObject(
                "SELECT reported_state FROM machine WHERE id = ?", String.class, machineId);
    }

    private int machineVersion(String machineId) {
        return jdbcTemplate.queryForObject(
                "SELECT version FROM machine WHERE id = ?", Integer.class, machineId);
    }
}
