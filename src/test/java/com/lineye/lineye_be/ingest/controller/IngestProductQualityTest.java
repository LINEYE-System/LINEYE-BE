package com.lineye.lineye_be.ingest.controller;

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

import java.math.BigDecimal;
import java.time.OffsetDateTime;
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
class IngestProductQualityTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ApiKeyService apiKeyService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JsonMapper jsonMapper;

    @Autowired
    private MemberMapper memberMapper;

    @Autowired
    private TokenService tokenService;

    private String apiKey;
    private String authorization;
    private Long qualityMemberId;
    private String productId;

    @BeforeEach
    void setUp() {
        apiKey = apiKeyService.registerKey("M01");
        productId = "QUALITY-" + UUID.randomUUID();
        Member member = new Member();
        member.setLoginId("auto-quality-" + UUID.randomUUID());
        member.setPasswordHash("test-hash");
        member.setName("품질 테스트");
        memberMapper.insert(member);
        jdbcTemplate.update("UPDATE member SET role = 'QUALITY' WHERE id = ?", member.getId());
        member.setRole(Role.QUALITY);
        qualityMemberId = member.getId();
        authorization = "Bearer " + tokenService.createAccessToken(member);
    }

    @ParameterizedTest
    @ValueSource(strings = {"L", "R"})
    void 좌우_체결이_모두_정상이면_READY로_전환하고_재전송해도_이력은_한_건이다(String firstPosition) throws Exception {
        TighteningRunRequest first = normalRequest(firstPosition, 90001L);
        TighteningRunRequest second = normalRequest("L".equals(firstPosition) ? "R" : "L", 90002L);

        ingest(first).andExpect(status().isCreated());
        assertProduct("WAITING", 0);
        assertThat(events()).isEmpty();

        ingest(second).andExpect(status().isCreated());
        assertProduct("READY", 1);
        assertEvent("READY", "WAITING", "READY", "좌우 체결 완료·정상", null);
        assertThat(count("SELECT COUNT(*) FROM incident_product WHERE product_id = ?", productId)).isZero();

        ingest(second).andExpect(status().isOk());
        assertProduct("READY", 1);
        assertThat(events()).hasSize(1);

        mockMvc.perform(get("/api/v1/products").param("productId", productId)
                        .header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].status").value("READY"))
                .andExpect(jsonPath("$.items[0].version").value(1));
    }

    @ParameterizedTest
    @CsvSource(value = {
            "NOK,1.406,자동 보류: NOK",
            "OK,1.420,자동 보류: SPC 이상",
            "OK,,자동 보류: SPC 평가 불가"
    })
    void 한쪽에서_이상이_발생하면_즉시_보류하고_대응_건에_연결한다(String result, String torque,
                                                    String reason) throws Exception {
        TighteningRunRequest abnormal = request("L", 90001L, result, torque, null);
        ingest(abnormal).andExpect(status().isCreated());
        Long incidentId = incidentId(abnormal);

        assertProduct("HOLD", 1);
        assertEvent("AUTO_HOLD", "WAITING", "HOLD", reason, incidentId);
        assertLinked(incidentId, reason);

        mockMvc.perform(get("/api/v1/products/{id}", productId).header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.product.status").value("HOLD"))
                .andExpect(jsonPath("$.product.holdReason").value(reason))
                .andExpect(jsonPath("$.qualityEvents[0].eventType").value("AUTO_HOLD"))
                .andExpect(jsonPath("$.qualityEvents[0].incidentId").value(String.valueOf(incidentId)));

        mockMvc.perform(get("/api/v1/alerts/{id}/related-products", incidentId)
                        .header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(productId))
                .andExpect(jsonPath("$.items[0].linked").value(true))
                .andExpect(jsonPath("$.items[0].status").value("HOLD"));

        // 나머지 체결이 정상이더라도 기존 보류를 해제하지 않는다.
        ingest(normalRequest("R", 90002L)).andExpect(status().isCreated());
        ingest(abnormal).andExpect(status().isOk());
        assertProduct("HOLD", 1);
        assertThat(events()).hasSize(1);
        assertLinked(incidentId, reason);
    }

    @Test
    void 양쪽에서_이상이_발생해도_자동_보류_이력과_제품_연결은_한_건이다() throws Exception {
        TighteningRunRequest left = request("L", 90001L, "NOK", "1.406", null);
        TighteningRunRequest right = request("R", 90002L, "NOK", "1.414", null);
        ingest(left).andExpect(status().isCreated());
        ingest(right).andExpect(status().isCreated());

        Long incidentId = incidentId(left);
        assertThat(incidentId(right)).isEqualTo(incidentId);
        assertProduct("HOLD", 1);
        assertEvent("AUTO_HOLD", "WAITING", "HOLD", "자동 보류: NOK", incidentId);
        assertLinked(incidentId, "자동 보류: NOK");
    }

    @Test
    void 수동_보류한_제품에_새_경보가_발생해도_보류_사유와_이력을_유지한다() throws Exception {
        ingest(normalRequest("L", 90001L)).andExpect(status().isCreated());
        mockMvc.perform(post("/api/v1/products/{id}/hold", productId)
                        .header(HttpHeaders.AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(Map.of("version", 0, "reason", "수동 보류"))))
                .andExpect(status().isOk());

        TighteningRunRequest abnormal = request("R", 90002L, "NOK", "1.414", null);
        ingest(abnormal).andExpect(status().isCreated());
        assertProduct("HOLD", 1);
        assertThat(events()).hasSize(1);
        assertThat(events().get(0).get("event_type")).isEqualTo("MANUAL_HOLD");
        assertThat(events().get(0).get("reason")).isEqualTo("수동 보류");
        assertLinked(incidentId(abnormal), "자동 보류: NOK");
    }

    @Test
    void 수동_보류_제품은_좌우_체결이_정상이어도_READY로_변경되지_않는다() throws Exception {
        ingest(normalRequest("L", 90001L)).andExpect(status().isCreated());
        mockMvc.perform(post("/api/v1/products/{id}/hold", productId)
                        .header(HttpHeaders.AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(Map.of("version", 0, "reason", "수동 보류"))))
                .andExpect(status().isOk());

        ingest(normalRequest("R", 90002L)).andExpect(status().isCreated());
        assertProduct("HOLD", 1);
        assertThat(events()).hasSize(1);
        assertThat(events().get(0).get("event_type")).isEqualTo("MANUAL_HOLD");
    }

    @ParameterizedTest
    @ValueSource(strings = {"APPROVED", "SCRAPPED"})
    void 종료된_품질_상태는_추가_경보가_발생해도_변경하지_않는다(String finalStatus) throws Exception {
        ingest(normalRequest("L", 90001L)).andExpect(status().isCreated());
        jdbcTemplate.update("UPDATE product SET status = ?, version = 3 WHERE id = ?", finalStatus, productId);

        ingest(request("R", 90002L, "NOK", "1.414", null)).andExpect(status().isCreated());
        assertProduct(finalStatus, 3);
        assertThat(events()).isEmpty();
        assertThat(count("SELECT COUNT(*) FROM incident_product WHERE product_id = ?", productId)).isZero();
    }

    @Test
    void 이전에_수집된_이상_체결이_있는_대기_제품도_다음_수집_시_자동_보류한다() throws Exception {
        TighteningRunRequest first = request("L", 90001L, "NOK", "1.406", null);
        ingest(first).andExpect(status().isCreated());
        Long incidentId = incidentId(first);

        // 자동 판정 도입 전에 저장된 제품과 경보 상태를 재현한다.
        jdbcTemplate.update("DELETE FROM quality_event WHERE product_id = ?", productId);
        jdbcTemplate.update("DELETE FROM incident_product WHERE product_id = ?", productId);
        jdbcTemplate.update("UPDATE product SET status = 'WAITING', version = 0 WHERE id = ?", productId);

        ingest(normalRequest("R", 90002L)).andExpect(status().isCreated());
        assertProduct("HOLD", 1);
        assertEvent("AUTO_HOLD", "WAITING", "HOLD", "자동 보류: NOK", incidentId);
        assertLinked(incidentId, "자동 보류: NOK");
    }

    @Test
    void 시험_가동_제품은_정규_생산_품질_상태와_이력의_자동_판정_대상이_아니다() throws Exception {
        jdbcTemplate.update("""
                INSERT INTO incident (machine_id, first_at, last_at)
                VALUES ('M01', CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6))
                """);
        Long incidentId = jdbcTemplate.queryForObject(
                "SELECT id FROM incident WHERE machine_id = 'M01'", Long.class);
        jdbcTemplate.update("""
                INSERT INTO test_session (machine_id, incident_id, requested_by, status, target_count)
                VALUES ('M01', ?, ?, 'RUNNING', 10)
                """, incidentId, qualityMemberId);
        Long sessionId = jdbcTemplate.queryForObject(
                "SELECT id FROM test_session WHERE incident_id = ?", Long.class, incidentId);

        ingest(request("L", 90001L, "NOK", "1.406", sessionId)).andExpect(status().isCreated());
        ingest(request("R", 90002L, "OK", "1.414", sessionId)).andExpect(status().isCreated());
        assertProduct("WAITING", 0);
        assertThat(events()).isEmpty();
        assertThat(count("SELECT COUNT(*) FROM incident_product WHERE product_id = ?", productId)).isZero();
    }

    private TighteningRunRequest normalRequest(String position, long sequence) {
        return request(position, sequence, "OK", "L".equals(position) ? "1.406" : "1.414", null);
    }

    private TighteningRunRequest request(String position, long sequence, String result, String torque, Long sessionId) {
        OffsetDateTime endedAt = OffsetDateTime.parse("2026-12-22T10:00:02+09:00").plusSeconds(sequence - 90001);
        BigDecimal torqueValue = torque == null ? null : new BigDecimal(torque);
        BigDecimal angle = new BigDecimal("L".equals(position) ? "110" : "73");
        BigDecimal time = new BigDecimal("L".equals(position) ? "2" : "1.72");
        return new TighteningRunRequest(
                UUID.randomUUID().toString(), "M01", productId, sequence, position,
                sessionId == null ? "PRODUCTION" : "TEST", sessionId,
                endedAt.minusSeconds(2), endedAt, result, torqueValue, angle, time,
                List.of(new StepRequest(1, "Tightening", result, torqueValue, angle, time))
        );
    }

    private ResultActions ingest(TighteningRunRequest request) throws Exception {
        return mockMvc.perform(post("/api/v1/ingest/runs")
                .header("X-API-Key", apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(request)));
    }

    private void assertProduct(String status, int version) {
        Map<String, Object> product = jdbcTemplate.queryForMap(
                "SELECT status, version FROM product WHERE id = ?", productId);
        assertThat(product.get("status")).isEqualTo(status);
        assertThat(product.get("version")).isEqualTo(version);
    }

    private List<Map<String, Object>> events() {
        return jdbcTemplate.queryForList(
                "SELECT * FROM quality_event WHERE product_id = ? ORDER BY id", productId);
    }

    private void assertEvent(String type, String from, String to, String reason, Long incidentId) {
        List<Map<String, Object>> events = events();
        assertThat(events).hasSize(1);
        Map<String, Object> event = events.get(0);
        assertThat(event.get("event_type")).isEqualTo(type);
        assertThat(event.get("from_status")).isEqualTo(from);
        assertThat(event.get("to_status")).isEqualTo(to);
        assertThat(event.get("reason")).isEqualTo(reason);
        assertThat(event.get("actor_id")).isNull();
        assertThat(event.get("incident_id")).isEqualTo(incidentId);
    }

    private Long incidentId(TighteningRunRequest request) {
        return jdbcTemplate.queryForObject(
                "SELECT DISTINCT incident_id FROM alert WHERE run_id = ?", Long.class, request.eventId());
    }

    private void assertLinked(Long incidentId, String reason) {
        Map<String, Object> link = jdbcTemplate.queryForMap(
                "SELECT * FROM incident_product WHERE product_id = ?", productId);
        assertThat(link.get("incident_id")).isEqualTo(incidentId);
        assertThat(link.get("reason")).isEqualTo(reason);
        assertThat(link.get("linked_by")).isNull();
    }

    private int count(String sql, Object... args) {
        return jdbcTemplate.queryForObject(sql, Integer.class, args);
    }
}
