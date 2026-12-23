package com.lineye.lineye_be.alert.controller;

import com.lineye.lineye_be.TestcontainersConfiguration;
import com.lineye.lineye_be.alert.dto.Incident;
import com.lineye.lineye_be.alert.mapper.IncidentMapper;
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

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 마지막 경보 시각은 모두 2026-12-18 09:10
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AlertCloseTest {

    private static final String BEFORE_ALERT = "2026-12-18 09:00:00+09:00";
    private static final String AFTER_ALERT = "2026-12-18 10:00:00+09:00";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MemberMapper memberMapper;

    @Autowired
    private TokenService tokenService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private IncidentMapper incidentMapper;

    private Member quality;
    private String qualityToken;

    @BeforeEach
    void setUp() {
        quality = createMember("close01", Role.QUALITY);
        qualityToken = tokenService.createAccessToken(quality);
    }

    @Test
    void 조건을_모두_갖추면_종료되고_종료자와_사유가_남는다() throws Exception {
        Long id = createIncident("M01", "REVIEWED");
        addDecision(id, AFTER_ALERT);
        linkProduct(id, "M01", "SCRAPPED");

        mockMvc.perform(get("/api/v1/alerts/{id}", id).header(HttpHeaders.AUTHORIZATION, "Bearer " + qualityToken))
                .andExpect(jsonPath("$.allowedActions", hasItem("CLOSE")));

        close(qualityToken, id, 3)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.incident.status").value("CLOSED"))
                .andExpect(jsonPath("$.incident.closedAt").isNotEmpty())
                .andExpect(jsonPath("$.incident.version").value(4));

        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT closed_by, close_reason FROM incident WHERE id = ?", id);
        assertThat(((Number) row.get("closed_by")).longValue()).isEqualTo(quality.getId());
        assertThat(row.get("close_reason")).isEqualTo("조치 완료");

        close(qualityToken, id, 4)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STATE_CONFLICT"));
    }

    @Test
    void 조건이_하나라도_빠지면_409와_이유를_알려_준다() throws Exception {
        Long notReviewed = createIncident("M01", "SUBMITTED");
        addDecision(notReviewed, AFTER_ALERT);
        expectConflict(notReviewed, "승인되어야");

        Long noGround = createIncident("M02", "REVIEWED");
        expectConflict(noGround, "마지막 경보 이후");

        // 판단한 뒤 새 경보가 왔으면 근거로 인정하지 않는다
        Long oldDecision = createIncident("M03", "REVIEWED");
        addDecision(oldDecision, BEFORE_ALERT);
        expectConflict(oldDecision, "마지막 경보 이후");

        Long held = createIncident("M04", "REVIEWED");
        addDecision(held, AFTER_ALERT);
        linkProduct(held, "M04", "HOLD");
        expectConflict(held, "제품 1개");
    }

    @Test
    void 시험_가동_통과도_근거가_되고_예전_version은_409_생산_담당자는_403이다() throws Exception {
        Long id = createIncident("M05", "REVIEWED");
        jdbcTemplate.update("""
                INSERT INTO test_session (machine_id, incident_id, requested_by, status, ended_at)
                VALUES ('M05', ?, ?, 'PASSED', ?)""", id, quality.getId(), AFTER_ALERT);

        String producerToken = tokenService.createAccessToken(createMember("close02", Role.PRODUCTION));
        close(producerToken, id, 3).andExpect(status().isForbidden());

        close(qualityToken, id, 2)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("VERSION_CONFLICT"));

        close(qualityToken, id, 3).andExpect(status().isOk());
    }

    @Test
    void 종료_조건_조회_후_자동_보류_제품이_연결되면_종료_갱신을_차단한다() {
        Long id = createIncident("M01", "REVIEWED");
        Incident snapshot = incidentMapper.findById(id).orElseThrow();
        assertThat(incidentMapper.countHeldProducts(id)).isZero();

        linkProduct(id, "M01", "HOLD");

        assertThat(incidentMapper.close(snapshot, quality.getId(), "조치 완료")).isZero();
        assertThat(incidentMapper.findById(id).orElseThrow().getStatus()).isEqualTo(snapshot.getStatus());
    }

    private void expectConflict(Long id, String message) throws Exception {
        close(qualityToken, id, 3)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STATE_CONFLICT"))
                .andExpect(jsonPath("$.message", containsString(message)));
    }

    private ResultActions close(String token, Long id, int version) throws Exception {
        return mockMvc.perform(post("/api/v1/alerts/{id}/close", id)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":" + version + ",\"reason\":\"조치 완료\"}"));
    }

    private Long createIncident(String machineId, String status) {
        jdbcTemplate.update("""
                INSERT INTO incident (machine_id, status, first_at, last_at, version)
                VALUES (?, ?, '2026-12-18 09:10:00+09:00', '2026-12-18 09:10:00+09:00', 3)""", machineId, status);
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private void addDecision(Long incidentId, String decidedAt) {
        jdbcTemplate.update("""
                INSERT INTO production_decision (incident_id, actor_id, reason, decided_at)
                VALUES (?, ?, '단발성 이상', ?)""", incidentId, quality.getId(), decidedAt);
    }

    private void linkProduct(Long incidentId, String machineId, String status) {
        String productId = "CLOSE-" + machineId;
        jdbcTemplate.update("INSERT INTO product (id, machine_id, status) VALUES (?, ?, ?)",
                productId, machineId, status);
        jdbcTemplate.update("INSERT INTO incident_product (incident_id, product_id, reason) VALUES (?, ?, '자동 보류')",
                incidentId, productId);
    }

    private Member createMember(String loginId, Role role) {
        Member member = new Member();
        member.setLoginId(loginId);
        member.setPasswordHash("hash");
        member.setName("종료테스트");
        memberMapper.insert(member);
        jdbcTemplate.update("UPDATE member SET role = ? WHERE id = ?", role.name(), member.getId());
        member.setRole(role);
        return member;
    }
}
