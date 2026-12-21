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

import java.util.List;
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
class ProductHoldTest {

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
        quality = createMember("phold01", Role.QUALITY);
        qualityToken = tokenService.createAccessToken(quality);
    }

    @Test
    void 준비_제품을_보류하고_이미_보류면_사유가_추가된다() throws Exception {
        insertProduct("HD-1", "READY", 0);

        hold(qualityToken, "HD-1", 0, "외관 의심")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("HD-1"))
                .andExpect(jsonPath("$.status").value("HOLD"))
                .andExpect(jsonPath("$.holdReason").value("외관 의심"))
                .andExpect(jsonPath("$.version").value(1));

        // 이미 보류된 제품: 상태는 그대로, 사유(이력)만 추가되고 version은 늘어난다
        hold(qualityToken, "HD-1", 1, "같은 로트 추가 확인 필요")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("HOLD"))
                .andExpect(jsonPath("$.holdReason").value("같은 로트 추가 확인 필요"))
                .andExpect(jsonPath("$.version").value(2));

        List<Map<String, Object>> events = jdbcTemplate.queryForList(
                "SELECT event_type, from_status, to_status, actor_id FROM quality_event WHERE product_id = 'HD-1' ORDER BY id");
        assertThat(events).hasSize(2);
        assertThat(events.get(0).get("event_type")).isEqualTo("MANUAL_HOLD");
        assertThat(events.get(0).get("from_status")).isEqualTo("READY");
        assertThat(events.get(1).get("from_status")).isEqualTo("HOLD");
        assertThat(((Number) events.get(1).get("actor_id")).longValue()).isEqualTo(quality.getId());
    }

    @Test
    void 예전_version이나_끝난_제품이면_409이고_사유가_없으면_400이다() throws Exception {
        insertProduct("HD-2", "WAITING", 3);
        insertProduct("HD-3", "APPROVED", 1);

        hold(qualityToken, "HD-2", 2, "의심")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("VERSION_CONFLICT"));
        hold(qualityToken, "HD-3", 1, "의심")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STATE_CONFLICT"));
        hold(qualityToken, "HD-2", 3, " ")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("reason"));

        Integer events = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM quality_event WHERE product_id IN ('HD-2', 'HD-3')", Integer.class);
        assertThat(events).isZero();
    }

    @Test
    void 생산_담당자는_보류할_수_없다() throws Exception {
        insertProduct("HD-4", "READY", 0);
        String producerToken = tokenService.createAccessToken(createMember("phold02", Role.PRODUCTION));

        hold(producerToken, "HD-4", 0, "의심")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    private ResultActions hold(String token, String productId, int version, String reason) throws Exception {
        return mockMvc.perform(post("/api/v1/products/{id}/hold", productId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":%d,\"reason\":\"%s\"}".formatted(version, reason)));
    }

    private void insertProduct(String id, String status, int version) {
        jdbcTemplate.update("INSERT INTO product (id, machine_id, status, version) VALUES (?, 'M01', ?, ?)",
                id, status, version);
    }

    private Member createMember(String loginId, Role role) {
        Member member = new Member();
        member.setLoginId(loginId);
        member.setPasswordHash("hash");
        member.setName("보류테스트");
        memberMapper.insert(member);
        jdbcTemplate.update("UPDATE member SET role = ? WHERE id = ?", role.name(), member.getId());
        member.setRole(role);
        return member;
    }
}