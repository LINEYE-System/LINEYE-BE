package com.lineye.lineye_be.product.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.lineye.lineye_be.TestcontainersConfiguration;
import com.lineye.lineye_be.member.dto.Member;
import com.lineye.lineye_be.member.dto.Role;
import com.lineye.lineye_be.member.mapper.MemberMapper;
import com.lineye.lineye_be.member.service.TokenService;
import java.util.Map;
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

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class RelatedProductLinkTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MemberMapper memberMapper;

    @Autowired
    private TokenService tokenService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Member quality;
    private String qualityToken;

    @BeforeEach
    void setUp() {
        quality = createMember("rplink01", Role.QUALITY);
        qualityToken = tokenService.createAccessToken(quality);
    }

    @Test
    void 선택한_제품을_연결하고_대기_준비_제품만_보류한다() throws Exception {
        Long incidentId = insertIncident("M01", "IN_PROGRESS", 1);
        insertProduct("LK-1", "M01", "READY");     // 새로 보류된다
        insertProduct("LK-2", "M01", "APPROVED");  // 연결만, 상태 그대로
        insertProduct("LK-3", "M01", "HOLD");      // 이미 연결·보류됨
        jdbcTemplate.update("INSERT INTO incident_product (incident_id, product_id, reason) VALUES (?, 'LK-3', '자동 보류: NOK')",
                incidentId);

        link(qualityToken, incidentId, 1, "[\"LK-1\", \"LK-2\", \"LK-3\", \"LK-1\"]", "같은 시간대 영향 의심")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.incident.id").value(String.valueOf(incidentId)))
                .andExpect(jsonPath("$.incident.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.incident.version").value(2))
                .andExpect(jsonPath("$.heldProductIds.length()").value(1))
                .andExpect(jsonPath("$.heldProductIds[0]").value("LK-1"));

        Integer links = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM incident_product WHERE incident_id = ?", Integer.class, incidentId);
        assertThat(links).isEqualTo(3);
        String lk3Reason = jdbcTemplate.queryForObject(
                "SELECT reason FROM incident_product WHERE incident_id = ? AND product_id = 'LK-3'", String.class, incidentId);
        assertThat(lk3Reason).isEqualTo("자동 보류: NOK");
        String lk2Status = jdbcTemplate.queryForObject("SELECT status FROM product WHERE id = 'LK-2'", String.class);
        assertThat(lk2Status).isEqualTo("APPROVED");

        Map<String, Object> event = jdbcTemplate.queryForMap(
                "SELECT event_type, from_status, incident_id, actor_id FROM quality_event WHERE product_id = 'LK-1'");
        assertThat(event.get("event_type")).isEqualTo("MANUAL_HOLD");
        assertThat(event.get("from_status")).isEqualTo("READY");
        assertThat(((Number) event.get("incident_id")).longValue()).isEqualTo(incidentId);

        // 같은 화면(예전 version)에서 다시 보내면 409
        link(qualityToken, incidentId, 1, "[\"LK-1\"]", "다시")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("VERSION_CONFLICT"));
    }

    @Test
    void 다른_설비나_없는_제품이면_400이고_종료된_대응_건이면_409다() throws Exception {
        Long incidentId = insertIncident("M01", "NEW", 0);
        Long closedId = insertIncident("M02", "CLOSED", 3);
        insertProduct("LK-4", "M01", "READY");
        insertProduct("LK-5", "M02", "READY");

        link(qualityToken, incidentId, 0, "[\"LK-4\", \"LK-5\", \"NO-SUCH\"]", "영향 의심")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("productIds"))
                .andExpect(jsonPath("$.fieldErrors[0].message").value("같은 설비의 정규 생산 제품만 연결할 수 있습니다: LK-5, NO-SUCH"));
        link(qualityToken, incidentId, 0, "[]", "영향 의심")
                .andExpect(status().isBadRequest());
        link(qualityToken, closedId, 3, "[\"LK-5\"]", "영향 의심")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STATE_CONFLICT"));

        // 아무것도 바뀌지 않았다
        Integer version = jdbcTemplate.queryForObject("SELECT version FROM incident WHERE id = ?", Integer.class, incidentId);
        assertThat(version).isZero();
        String lk4Status = jdbcTemplate.queryForObject("SELECT status FROM product WHERE id = 'LK-4'", String.class);
        assertThat(lk4Status).isEqualTo("READY");
    }

    @Test
    void 생산_담당자는_연결할_수_없다() throws Exception {
        Long incidentId = insertIncident("M01", "NEW", 0);
        insertProduct("LK-6", "M01", "READY");
        String producerToken = tokenService.createAccessToken(createMember("rplink02", Role.PRODUCTION));

        link(producerToken, incidentId, 0, "[\"LK-6\"]", "영향 의심")
                .andExpect(status().isForbidden());
    }

    private ResultActions link(String token, Long incidentId, int version, String productIdsJson, String reason)
            throws Exception {
        return mockMvc.perform(post("/api/v1/alerts/{id}/related-products", incidentId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":%d,\"productIds\":%s,\"reason\":\"%s\"}".formatted(version, productIdsJson, reason)));
    }

    private Long insertIncident(String machineId, String status, int version) {
        jdbcTemplate.update("""
                INSERT INTO incident (machine_id, status, first_at, last_at, version)
                VALUES (?, ?, '2026-12-18 10:00:00+09:00', '2026-12-18 10:00:00+09:00', ?)""", machineId, status, version);
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private void insertProduct(String id, String machineId, String status) {
        jdbcTemplate.update("INSERT INTO product (id, machine_id, status) VALUES (?, ?, ?)", id, machineId, status);
    }

    private Member createMember(String loginId, Role role) {
        Member member = new Member();
        member.setLoginId(loginId);
        member.setPasswordHash("hash");
        member.setName("연결테스트");
        memberMapper.insert(member);
        jdbcTemplate.update("UPDATE member SET role = ? WHERE id = ?", role.name(), member.getId());
        member.setRole(role);
        return member;
    }
}