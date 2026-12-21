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
class ProductInspectionTest {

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
        quality = createMember("pinsp01", Role.QUALITY);
        qualityToken = tokenService.createAccessToken(quality);
    }

    @Test
    void 보류_제품에_검사를_기록하면_201이고_상태는_HOLD_그대로다() throws Exception {
        insertProduct("IN-1", "HOLD", 2, true, true);

        inspect(qualityToken, "IN-1", 2, "PASS", "외부 모의 검사 양호")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.inspection.result").value("PASS"))
                .andExpect(jsonPath("$.inspection.note").value("외부 모의 검사 양호"))
                .andExpect(jsonPath("$.inspection.inspectorId").value(String.valueOf(quality.getId())))
                .andExpect(jsonPath("$.inspection.inspectorName").value("검사테스트"))
                .andExpect(jsonPath("$.product.id").value("IN-1"))
                .andExpect(jsonPath("$.product.status").value("HOLD"))
                .andExpect(jsonPath("$.product.version").value(3));

        Map<String, Object> event = jdbcTemplate.queryForMap("""
                SELECT e.event_type, e.from_status, e.to_status, e.inspection_id, i.result
                FROM quality_event e JOIN inspection i ON i.id = e.inspection_id
                WHERE e.product_id = 'IN-1'""");
        assertThat(event.get("event_type")).isEqualTo("INSPECT");
        assertThat(event.get("to_status")).isEqualTo("HOLD");
        assertThat(event.get("result")).isEqualTo("PASS");
    }

    @Test
    void PASS는_좌우_완료가_필요하고_보류가_아니거나_예전_version이면_409다() throws Exception {
        insertProduct("IN-2", "HOLD", 0, true, false);   // 오른쪽 체결 없음
        insertProduct("IN-3", "READY", 0, true, true);

        inspect(qualityToken, "IN-2", 0, "PASS", "양호")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STATE_CONFLICT"));
        inspect(qualityToken, "IN-3", 0, "FAIL", "부적합")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STATE_CONFLICT"));
        inspect(qualityToken, "IN-2", 5, "FAIL", "부적합")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("VERSION_CONFLICT"));
        inspect(qualityToken, "IN-2", 0, "FAIL", " ")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("note"));

        // FAIL은 좌우가 다 없어도 기록할 수 있다
        inspect(qualityToken, "IN-2", 0, "FAIL", "왼쪽 토크 부족")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.product.version").value(1));
    }

    @Test
    void 생산_담당자는_검사를_기록할_수_없다() throws Exception {
        insertProduct("IN-4", "HOLD", 0, true, true);
        String producerToken = tokenService.createAccessToken(createMember("pinsp02", Role.PRODUCTION));

        inspect(producerToken, "IN-4", 0, "PASS", "양호")
                .andExpect(status().isForbidden());
        Integer inspections = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM inspection WHERE product_id = 'IN-4'", Integer.class);
        assertThat(inspections).isZero();
    }

    private ResultActions inspect(String token, String productId, int version, String result, String note)
            throws Exception {
        return mockMvc.perform(post("/api/v1/products/{id}/inspections", productId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":%d,\"result\":\"%s\",\"note\":\"%s\"}".formatted(version, result, note)));
    }

    // 제품과 좌우 체결 작업(있는 쪽만)을 넣는다
    private void insertProduct(String id, String status, int version, boolean left, boolean right) {
        jdbcTemplate.update("INSERT INTO product (id, machine_id, status, version) VALUES (?, 'M01', ?, ?)",
                id, status, version);
        if (left) {
            insertRun(id, "L");
        }
        if (right) {
            insertRun(id, "R");
        }
    }

    private void insertRun(String productId, String position) {
        jdbcTemplate.update("""
                        INSERT INTO tightening_run (event_id, machine_id, product_id, sequence, position, mode, program_key,
                                                    started_at, ended_at, result, spc_status, payload_hash)
                        VALUES (?, 'M01', ?, ?, ?, 'PRODUCTION', 'S04_STANDARD', '2026-12-18 10:00:00+09:00',
                                '2026-12-18 10:00:02+09:00', 'OK', 'NORMAL', 'test')""",
                UUID.randomUUID().toString(), productId, sequence++, position);
    }

    private Member createMember(String loginId, Role role) {
        Member member = new Member();
        member.setLoginId(loginId);
        member.setPasswordHash("hash");
        member.setName("검사테스트");
        memberMapper.insert(member);
        jdbcTemplate.update("UPDATE member SET role = ? WHERE id = ?", role.name(), member.getId());
        member.setRole(role);
        return member;
    }
}