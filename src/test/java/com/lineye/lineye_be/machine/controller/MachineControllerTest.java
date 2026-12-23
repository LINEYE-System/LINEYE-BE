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
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.time.OffsetDateTime;
import java.util.Map;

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
class MachineControllerTest {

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
    private String m01ApiKey;

    @BeforeEach
    void setUp() {
        qualityToken = createToken(Role.QUALITY);
        m01ApiKey = apiKeyService.registerKey("M01");
    }

    @ParameterizedTest
    @EnumSource(Role.class)
    void 생산과_품질_담당자가_설비를_조회한다(Role role) throws Exception {
        String token = role == Role.QUALITY ? qualityToken : createToken(role);

        detail("M01", token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("M01"))
                .andExpect(jsonPath("$.name").value("1호기"))
                .andExpect(jsonPath("$.reportedState").value("STOPPED"))
                .andExpect(jsonPath("$.version").value(0));
    }

    @Test
    void DB의_설비_정보와_시각을_반환하고_조회로_최근_통신_시각을_변경하지_않는다() throws Exception {
        OffsetDateTime reportedAt = OffsetDateTime.parse("2026-12-22T10:00:00+09:00");
        OffsetDateTime lastSeenAt = OffsetDateTime.parse("2026-12-22T10:00:05+09:00");
        jdbcTemplate.update("""
                UPDATE machine
                SET name = '조회 테스트 설비', reported_state = 'TEST_RUNNING',
                    reported_at = ?, last_seen_at = ?, version = 7
                WHERE id = 'M01'
                """, reportedAt, lastSeenAt);

        for (int i = 0; i < 2; i++) {
            String body = detail("M01", qualityToken)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value("M01"))
                    .andExpect(jsonPath("$.name").value("조회 테스트 설비"))
                    .andExpect(jsonPath("$.reportedState").value("TEST_RUNNING"))
                    .andExpect(jsonPath("$.version").value(7))
                    .andExpect(jsonPath("$.apiKey").doesNotExist())
                    .andExpect(jsonPath("$.apiKeyHash").doesNotExist())
                    .andExpect(jsonPath("$.api_key_hash").doesNotExist())
                    .andReturn().getResponse().getContentAsString();

            var response = jsonMapper.readTree(body);
            assertThat(response.size()).isEqualTo(6);
            assertThat(OffsetDateTime.parse(response.get("reportedAt").asString()).toInstant())
                    .isEqualTo(reportedAt.toInstant());
            assertThat(OffsetDateTime.parse(response.get("lastSeenAt").asString()).toInstant())
                    .isEqualTo(lastSeenAt.toInstant());
        }

        OffsetDateTime storedLastSeenAt = jdbcTemplate.queryForObject(
                "SELECT last_seen_at FROM machine WHERE id = 'M01'",
                (rs, rowNum) -> rs.getObject(1, OffsetDateTime.class));
        assertThat(storedLastSeenAt.toInstant()).isEqualTo(lastSeenAt.toInstant());
    }

    @Test
    void 아직_통신하지_않은_설비의_시각은_null이다() throws Exception {
        detail("M01", qualityToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reportedAt").value(nullValue()))
                .andExpect(jsonPath("$.lastSeenAt").value(nullValue()));
    }

    @Test
    void 존재하지_않는_설비는_404를_반환한다() throws Exception {
        detail("M99", qualityToken)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void 로그인하지_않으면_401을_반환한다() throws Exception {
        mockMvc.perform(get("/api/v1/machines/M01"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void 설비_API_Key만으로는_사용자용_설비_조회를_할_수_없다() throws Exception {
        mockMvc.perform(get("/api/v1/machines/M01")
                        .header("X-API-Key", m01ApiKey))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void START와_STOP_ACK_반영_후_조회하면_변경된_상태와_version을_반환한다() throws Exception {
        String startId = createCommand("START", 0);
        detail("M01", qualityToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reportedState").value("STOPPED"))
                .andExpect(jsonPath("$.version").value(0));

        acknowledge(startId, "RUNNING", "2026-12-22T10:00:00+09:00");
        detail("M01", qualityToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reportedState").value("RUNNING"))
                .andExpect(jsonPath("$.reportedAt").isString())
                .andExpect(jsonPath("$.lastSeenAt").isString())
                .andExpect(jsonPath("$.version").value(1));

        String stopId = createCommand("STOP", 1);
        detail("M01", qualityToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reportedState").value("RUNNING"))
                .andExpect(jsonPath("$.version").value(1));

        acknowledge(stopId, "STOPPED", "2026-12-22T10:01:00+09:00");
        detail("M01", qualityToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reportedState").value("STOPPED"))
                .andExpect(jsonPath("$.version").value(2));

        // M01의 제어 결과가 다른 설비에 섞이지 않는다.
        detail("M02", qualityToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("M02"))
                .andExpect(jsonPath("$.reportedState").value("STOPPED"))
                .andExpect(jsonPath("$.version").value(0));
    }

    @ParameterizedTest
    @EnumSource(Role.class)
    void A02는_생산과_품질_담당자에게_전체_설비를_반환한다(Role role) throws Exception {
        String token = role == Role.QUALITY ? qualityToken : createToken(role);

        machines(token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.machines.length()").value(8))
                .andExpect(jsonPath("$.machines[*].id").value(
                        contains("M01", "M02", "M03", "M04", "M05", "M06", "M07", "M08")))
                .andExpect(jsonPath("$.machines[0].name").value("1호기"))
                .andExpect(jsonPath("$.machines[0].reportedState").value("STOPPED"))
                .andExpect(jsonPath("$.machines[0].version").value(0))
                .andExpect(jsonPath("$.machines[7].name").value("8호기"));
    }

    @Test
    void A02는_새로_등록된_설비까지_ID_오름차순으로_조회한다() throws Exception {
        jdbcTemplate.update("INSERT INTO machine (id, name) VALUES (?, ?), (?, ?)",
                "M09", "9호기", "M00", "0호기");

        machines(qualityToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.machines.length()").value(10))
                .andExpect(jsonPath("$.machines[*].id").value(
                        contains("M00", "M01", "M02", "M03", "M04", "M05", "M06", "M07", "M08", "M09")))
                .andExpect(jsonPath("$.machines[0].name").value("0호기"))
                .andExpect(jsonPath("$.machines[9].name").value("9호기"));
    }

    @Test
    void A02는_설비별_상태와_시각을_반환하고_조회로_DB를_변경하지_않는다() throws Exception {
        OffsetDateTime reportedAt = OffsetDateTime.parse("2026-12-22T10:00:00+09:00");
        OffsetDateTime lastSeenAt = OffsetDateTime.parse("2026-12-22T10:00:05+09:00");
        jdbcTemplate.update("""
                UPDATE machine
                SET name = '목록 조회 설비', reported_state = 'RUNNING',
                    reported_at = ?, last_seen_at = ?, version = 7
                WHERE id = 'M01'
                """, reportedAt, lastSeenAt);
        jdbcTemplate.update("""
                UPDATE machine
                SET reported_state = 'FAULT_STOPPED', version = 2
                WHERE id = 'M02'
                """);

        for (int i = 0; i < 2; i++) {
            String body = machines(qualityToken)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.machines[0].id").value("M01"))
                    .andExpect(jsonPath("$.machines[0].name").value("목록 조회 설비"))
                    .andExpect(jsonPath("$.machines[0].reportedState").value("RUNNING"))
                    .andExpect(jsonPath("$.machines[0].version").value(7))
                    .andExpect(jsonPath("$.machines[1].id").value("M02"))
                    .andExpect(jsonPath("$.machines[1].reportedState").value("FAULT_STOPPED"))
                    .andExpect(jsonPath("$.machines[1].version").value(2))
                    .andExpect(jsonPath("$.machines[2].id").value("M03"))
                    .andExpect(jsonPath("$.machines[2].reportedAt").value(nullValue()))
                    .andExpect(jsonPath("$.machines[2].lastSeenAt").value(nullValue()))
                    .andExpect(jsonPath("$.machines[0].apiKeyHash").doesNotExist())
                    .andExpect(jsonPath("$.machines[0].api_key_hash").doesNotExist())
                    .andExpect(jsonPath("$.machines[0].apiKey").doesNotExist())
                    .andReturn().getResponse().getContentAsString();

            var response = jsonMapper.readTree(body);
            assertThat(response.size()).isEqualTo(1);
            var machine = response.get("machines").get(0);
            assertThat(machine.size()).isEqualTo(6);
            assertThat(OffsetDateTime.parse(machine.get("reportedAt").asString()).toInstant())
                    .isEqualTo(reportedAt.toInstant());
            assertThat(OffsetDateTime.parse(machine.get("lastSeenAt").asString()).toInstant())
                    .isEqualTo(lastSeenAt.toInstant());
        }

        OffsetDateTime storedLastSeenAt = jdbcTemplate.queryForObject(
                "SELECT last_seen_at FROM machine WHERE id = 'M01'",
                (rs, rowNum) -> rs.getObject(1, OffsetDateTime.class));
        assertThat(storedLastSeenAt.toInstant()).isEqualTo(lastSeenAt.toInstant());
        assertThat(jdbcTemplate.queryForObject(
                "SELECT version FROM machine WHERE id = 'M01'", Integer.class)).isEqualTo(7);
    }

    @Test
    void A02는_START와_STOP_ACK_이후_해당_설비의_변경된_상태를_반환한다() throws Exception {
        String startId = createCommand("START", 0);

        machines(qualityToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.machines[0].reportedState").value("STOPPED"))
                .andExpect(jsonPath("$.machines[0].version").value(0));

        acknowledge(startId, "RUNNING", "2026-12-22T10:00:00+09:00");
        machines(qualityToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.machines[0].reportedState").value("RUNNING"))
                .andExpect(jsonPath("$.machines[0].reportedAt").isString())
                .andExpect(jsonPath("$.machines[0].lastSeenAt").isString())
                .andExpect(jsonPath("$.machines[0].version").value(1))
                .andExpect(jsonPath("$.machines[1].reportedState").value("STOPPED"))
                .andExpect(jsonPath("$.machines[1].version").value(0));

        String stopId = createCommand("STOP", 1);
        acknowledge(stopId, "STOPPED", "2026-12-22T10:01:00+09:00");

        machines(qualityToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.machines[0].reportedState").value("STOPPED"))
                .andExpect(jsonPath("$.machines[0].version").value(2))
                .andExpect(jsonPath("$.machines[1].version").value(0));
    }

    @Test
    void A02는_등록된_설비가_없으면_빈_목록을_반환한다() throws Exception {
        jdbcTemplate.update("DELETE FROM machine");

        machines(qualityToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.machines").isArray())
                .andExpect(jsonPath("$.machines").isEmpty());
    }

    @Test
    void A02는_회원_JWT가_없는_요청에_401을_반환한다() throws Exception {
        mockMvc.perform(get("/api/v1/machines"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        mockMvc.perform(get("/api/v1/machines")
                        .header("X-API-Key", m01ApiKey))
                .andExpect(status().isUnauthorized());
    }

    private ResultActions machines(String token) throws Exception {
        return mockMvc.perform(get("/api/v1/machines")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    private ResultActions detail(String machineId, String token) throws Exception {
        return mockMvc.perform(get("/api/v1/machines/{id}", machineId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    private String createCommand(String command, int version) throws Exception {
        String body = mockMvc.perform(post("/api/v1/machines/M01/commands")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + qualityToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(Map.of(
                                "command", command,
                                "reason", "설비 상세 조회 테스트",
                                "version", version))))
                .andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();
        return jsonMapper.readTree(body).get("commandId").asString();
    }

    private void acknowledge(String commandId, String state, String reportedAt) throws Exception {
        mockMvc.perform(post("/api/v1/ingest/commands/{id}/ack", commandId)
                        .header("X-API-Key", m01ApiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(Map.of(
                                "status", "APPLIED",
                                "reportedState", state,
                                "reportedAt", reportedAt))))
                .andExpect(status().isOk());
    }

    private String createToken(Role role) {
        String loginId = "machine-detail-" + role.name().toLowerCase();
        jdbcTemplate.update(
                "INSERT INTO member (login_id, password_hash, name, role) VALUES (?, ?, ?, ?)",
                loginId, "test-hash", "설비 조회 테스트", role.name());
        Member member = memberMapper.findByLoginId(loginId).orElseThrow();
        return tokenService.createAccessToken(member);
    }
}
