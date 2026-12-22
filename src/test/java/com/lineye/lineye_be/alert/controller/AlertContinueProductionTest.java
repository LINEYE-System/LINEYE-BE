package com.lineye.lineye_be.alert.controller;

import com.lineye.lineye_be.TestcontainersConfiguration;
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
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AlertContinueProductionTest {

    private static final String BODY = "{\"version\":0,\"reason\":\"단발성 이상, 이후 10건 정상\"}";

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
    private Long incidentId;

    @BeforeEach
    void setUp() {
        quality = createMember("cont01", Role.QUALITY);
        qualityToken = tokenService.createAccessToken(quality);

        jdbcTemplate.update("UPDATE machine SET reported_state = 'RUNNING' WHERE id = 'M06'");
        jdbcTemplate.update("""
                INSERT INTO incident (machine_id, status, first_at, last_at)
                VALUES ('M06', 'NEW', '2026-12-18 09:10:00+09:00', '2026-12-18 09:10:00+09:00')""");
        incidentId = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    @Test
    void 가동_중이면_판단과_근거가_남고_상태는_그대로_version만_오른다() throws Exception {
        continueProduction(qualityToken, BODY)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.incident.status").value("NEW"))
                .andExpect(jsonPath("$.incident.version").value(1));

        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT actor_id, reason FROM production_decision WHERE incident_id = ?", incidentId);
        assertThat(((Number) row.get("actor_id")).longValue()).isEqualTo(quality.getId());
        assertThat(row.get("reason")).isEqualTo("단발성 이상, 이후 10건 정상");

        // 화면이 예전 version을 들고 다시 보내면 409, 기록은 늘지 않는다
        continueProduction(qualityToken, BODY)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("VERSION_CONFLICT"));
        assertThat(countDecisions()).isEqualTo(1);

        getDetail().andExpect(jsonPath("$.allowedActions", hasItem("CONTINUE_PRODUCTION")));
    }

    @Test
    void 설비가_멈춰_있으면_409이고_버튼도_보이지_않는다() throws Exception {
        jdbcTemplate.update("UPDATE machine SET reported_state = 'FAULT_STOPPED' WHERE id = 'M06'");

        continueProduction(qualityToken, BODY)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STATE_CONFLICT"));
        assertThat(countDecisions()).isZero();

        getDetail().andExpect(jsonPath("$.allowedActions", not(hasItem("CONTINUE_PRODUCTION"))));
    }

    @Test
    void 생산_담당자는_403_근거가_비면_400으로_응답한다() throws Exception {
        String producerToken = tokenService.createAccessToken(createMember("cont02", Role.PRODUCTION));
        continueProduction(producerToken, BODY)
                .andExpect(status().isForbidden());

        continueProduction(qualityToken, "{\"version\":0,\"reason\":\" \"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("reason"));
        assertThat(countDecisions()).isZero();
    }

    private ResultActions continueProduction(String token, String body) throws Exception {
        return mockMvc.perform(post("/api/v1/alerts/{id}/continue-production", incidentId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private ResultActions getDetail() throws Exception {
        return mockMvc.perform(get("/api/v1/alerts/{id}", incidentId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + qualityToken))
                .andExpect(status().isOk());
    }

    private Integer countDecisions() {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM production_decision WHERE incident_id = ?", Integer.class, incidentId);
    }

    private Member createMember(String loginId, Role role) {
        Member member = new Member();
        member.setLoginId(loginId);
        member.setPasswordHash("hash");
        member.setName("지속판단테스트");
        memberMapper.insert(member);
        jdbcTemplate.update("UPDATE member SET role = ? WHERE id = ?", role.name(), member.getId());
        member.setRole(role);
        return member;
    }
}