package com.lineye.lineye_be.ingest.controller;

import com.lineye.lineye_be.TestcontainersConfiguration;
import com.lineye.lineye_be.alert.service.RunAlertService;
import com.lineye.lineye_be.ingest.dto.StepRequest;
import com.lineye.lineye_be.ingest.dto.TighteningRunRequest;
import com.lineye.lineye_be.machine.service.ApiKeyService;
import com.lineye.lineye_be.product.service.ProductQualityService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.AopTestUtils;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class IngestAlertRollbackTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ApiKeyService apiKeyService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JsonMapper jsonMapper;

    @MockitoSpyBean
    private RunAlertService runAlertService;

    @MockitoSpyBean
    private ProductQualityService productQualityService;

    @Test
    void 경보_생성_중_실패하면_대응_건과_체결_데이터까지_롤백한다() throws Exception {
        String apiKey = apiKeyService.registerKey("M01");
        String eventId = UUID.randomUUID().toString();
        String productId = "P-" + eventId;
        OffsetDateTime endedAt = OffsetDateTime.parse("2026-12-22T10:00:02+09:00");
        TighteningRunRequest request = new TighteningRunRequest(
                eventId, "M01", productId, 90001L, "L", "PRODUCTION", null,
                endedAt.minusSeconds(2), endedAt, "NOK",
                new BigDecimal("1.42"), new BigDecimal("110"), new BigDecimal("2"),
                List.of(new StepRequest(1, "Tightening", "NOK",
                        new BigDecimal("1.42"), new BigDecimal("110"), new BigDecimal("2")))
        );

        RunAlertService target = AopTestUtils.getUltimateTargetObject(runAlertService);
        doAnswer(invocation -> {
            invocation.callRealMethod();
            assertThat(count("SELECT COUNT(*) FROM incident WHERE machine_id = 'M01'")).isEqualTo(1);
            assertThat(count("SELECT COUNT(*) FROM alert WHERE run_id = ?", eventId)).isEqualTo(2);
            assertThat(count("SELECT COUNT(*) FROM spc_evaluation WHERE run_id = ?", eventId)).isEqualTo(3);
            throw new DuplicateKeyException("경보 저장 실패");
        }).when(target).createAlerts(any(), any());

        mockMvc.perform(post("/api/v1/ingest/runs")
                        .header("X-API-Key", apiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STATE_CONFLICT"));

        assertThat(count("SELECT COUNT(*) FROM incident WHERE machine_id = 'M01'")).isZero();
        assertThat(count("SELECT COUNT(*) FROM alert WHERE run_id = ?", eventId)).isZero();
        assertThat(count("SELECT COUNT(*) FROM product WHERE id = ?", productId)).isZero();
        assertThat(count("SELECT COUNT(*) FROM tightening_run WHERE event_id = ?", eventId)).isZero();
        assertThat(count("SELECT COUNT(*) FROM tightening_step WHERE run_id = ?", eventId)).isZero();
        assertThat(count("SELECT COUNT(*) FROM spc_evaluation WHERE run_id = ?", eventId)).isZero();
    }

    @Test
    void 제품_자동_판정에_실패하면_품질_이력과_경보까지_롤백한다() throws Exception {
        String apiKey = apiKeyService.registerKey("M01");
        String eventId = UUID.randomUUID().toString();
        String productId = "P-" + eventId;
        OffsetDateTime endedAt = OffsetDateTime.parse("2026-12-22T10:00:02+09:00");
        TighteningRunRequest request = new TighteningRunRequest(
                eventId, "M01", productId, 90001L, "L", "PRODUCTION", null,
                endedAt.minusSeconds(2), endedAt, "NOK",
                new BigDecimal("1.42"), new BigDecimal("110"), new BigDecimal("2"),
                List.of(new StepRequest(1, "Tightening", "NOK",
                        new BigDecimal("1.42"), new BigDecimal("110"), new BigDecimal("2")))
        );

        ProductQualityService target = AopTestUtils.getUltimateTargetObject(productQualityService);
        doAnswer(invocation -> {
            invocation.callRealMethod();
            assertThat(count("SELECT COUNT(*) FROM product WHERE id = ? AND status = 'HOLD'", productId)).isEqualTo(1);
            assertThat(count("SELECT COUNT(*) FROM quality_event WHERE product_id = ?", productId)).isEqualTo(1);
            assertThat(count("SELECT COUNT(*) FROM incident_product WHERE product_id = ?", productId)).isEqualTo(1);
            assertThat(count("SELECT COUNT(*) FROM alert WHERE run_id = ?", eventId)).isEqualTo(2);
            throw new DuplicateKeyException("품질 판정 저장 실패");
        }).when(target).evaluate(any());

        mockMvc.perform(post("/api/v1/ingest/runs")
                        .header("X-API-Key", apiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STATE_CONFLICT"));

        assertThat(count("SELECT COUNT(*) FROM quality_event WHERE product_id = ?", productId)).isZero();
        assertThat(count("SELECT COUNT(*) FROM incident_product WHERE product_id = ?", productId)).isZero();
        assertThat(count("SELECT COUNT(*) FROM incident WHERE machine_id = 'M01'")).isZero();
        assertThat(count("SELECT COUNT(*) FROM alert WHERE run_id = ?", eventId)).isZero();
        assertThat(count("SELECT COUNT(*) FROM product WHERE id = ?", productId)).isZero();
        assertThat(count("SELECT COUNT(*) FROM tightening_run WHERE event_id = ?", eventId)).isZero();
        assertThat(count("SELECT COUNT(*) FROM tightening_step WHERE run_id = ?", eventId)).isZero();
        assertThat(count("SELECT COUNT(*) FROM spc_evaluation WHERE run_id = ?", eventId)).isZero();
    }

    private int count(String sql, Object... args) {
        return jdbcTemplate.queryForObject(sql, Integer.class, args);
    }
}
