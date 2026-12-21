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
import java.util.UUID;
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
class ProductDispositionTest {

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
    private long sequence = 1;

    @BeforeEach
    void setUp() {
        quality = createMember("pdisp01", Role.QUALITY);
        qualityToken = tokenService.createAccessToken(quality);
    }

    @Test
    void 최신_검사가_PASS인_보류_제품과_준비_제품은_사용_승인된다() throws Exception {
        // DP-1: FAIL 뒤 PASS → 최신은 PASS
        insertProduct("DP-1", "HOLD", 2);
        insertInspection("DP-1", "FAIL", "2026-12-18 10:00:00+09:00");
        insertInspection("DP-1", "PASS", "2026-12-18 11:00:00+09:00");
        insertProduct("DP-2", "READY", 0);

        dispose(qualityToken, "DP-1", 2, "APPROVE", "재검사 양호")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("DP-1"))
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.version").value(3));
        dispose(qualityToken, "DP-2", 0, "APPROVE", "좌우 정상")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        Map<String, Object> event = jdbcTemplate.queryForMap(
                "SELECT event_type, from_status, to_status, reason FROM quality_event WHERE product_id = 'DP-1'");
        assertThat(event.get("event_type")).isEqualTo("APPROVE");
        assertThat(event.get("from_status")).isEqualTo("HOLD");
        assertThat(event.get("to_status")).isEqualTo("APPROVED");
        assertThat(event.get("reason")).isEqualTo("재검사 양호");

        // 끝난 제품은 다시 처리할 수 없다
        dispose(qualityToken, "DP-1", 3, "SCRAP", "x")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STATE_CONFLICT"));
    }

    @Test
    void 폐기는_최신_FAIL만_되고_미검사나_판단불가는_보류가_유지된다() throws Exception {
        insertProduct("DP-3", "HOLD", 1);
        insertInspection("DP-3", "FAIL", "2026-12-18 10:00:00+09:00");
        insertProduct("DP-4", "HOLD", 1);
        insertInspection("DP-4", "INCONCLUSIVE", "2026-12-18 10:00:00+09:00");
        insertProduct("DP-5", "HOLD", 0);  // 검사 기록 없음

        dispose(qualityToken, "DP-3", 1, "APPROVE", "x")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STATE_CONFLICT"));
        dispose(qualityToken, "DP-4", 1, "APPROVE", "x").andExpect(status().isConflict());
        dispose(qualityToken, "DP-4", 1, "SCRAP", "x").andExpect(status().isConflict());
        dispose(qualityToken, "DP-5", 0, "SCRAP", "x").andExpect(status().isConflict());
        dispose(qualityToken, "DP-3", 0, "SCRAP", "부적합 확인")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("VERSION_CONFLICT"));
        dispose(qualityToken, "DP-3", 1, "SCRAP", " ")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("reason"));

        dispose(qualityToken, "DP-3", 1, "SCRAP", "부적합 확인, 폐기")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SCRAPPED"))
                .andExpect(jsonPath("$.version").value(2));

        String dp4 = jdbcTemplate.queryForObject("SELECT status FROM product WHERE id = 'DP-4'", String.class);
        assertThat(dp4).isEqualTo("HOLD");
    }

    @Test
    void 생산_담당자는_처리할_수_없다() throws Exception {
        insertProduct("DP-6", "READY", 0);
        String producerToken = tokenService.createAccessToken(createMember("pdisp02", Role.PRODUCTION));

        dispose(producerToken, "DP-6", 0, "APPROVE", "x")
                .andExpect(status().isForbidden());
    }

    private ResultActions dispose(String token, String productId, int version, String decision, String reason)
            throws Exception {
        return mockMvc.perform(post("/api/v1/products/{id}/disposition", productId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":%d,\"decision\":\"%s\",\"reason\":\"%s\"}".formatted(version, decision, reason)));
    }

    // 좌우 체결이 모두 끝난 제품
    private void insertProduct(String id, String status, int version) {
        jdbcTemplate.update("INSERT INTO product (id, machine_id, status, version) VALUES (?, 'M01', ?, ?)",
                id, status, version);
        for (String position : new String[]{"L", "R"}) {
            jdbcTemplate.update("""
                            INSERT INTO tightening_run (event_id, machine_id, product_id, sequence, position, mode,
                                                        program_key, started_at, ended_at, result, spc_status, payload_hash)
                            VALUES (?, 'M01', ?, ?, ?, 'PRODUCTION', 'S04_STANDARD', '2026-12-18 09:00:00+09:00',
                                    '2026-12-18 09:00:02+09:00', 'OK', 'NORMAL', 'test')""",
                    UUID.randomUUID().toString(), id, sequence++, position);
        }
    }

    private void insertInspection(String productId, String result, String at) {
        jdbcTemplate.update("""
                INSERT INTO inspection (product_id, inspector_id, result, note, inspected_at)
                VALUES (?, ?, ?, '모의 검사', ?)""", productId, quality.getId(), result, at);
    }

    private Member createMember(String loginId, Role role) {
        Member member = new Member();
        member.setLoginId(loginId);
        member.setPasswordHash("hash");
        member.setName("처리테스트");
        memberMapper.insert(member);
        jdbcTemplate.update("UPDATE member SET role = ? WHERE id = ?", role.name(), member.getId());
        member.setRole(role);
        return member;
    }
}