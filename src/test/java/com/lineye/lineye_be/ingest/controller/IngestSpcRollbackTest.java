package com.lineye.lineye_be.ingest.controller;

import com.lineye.lineye_be.TestcontainersConfiguration;
import com.lineye.lineye_be.ingest.dto.StepRequest;
import com.lineye.lineye_be.ingest.dto.TighteningRunRequest;
import com.lineye.lineye_be.machine.service.ApiKeyService;
import com.lineye.lineye_be.spc.mapper.SpcMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class IngestSpcRollbackTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ApiKeyService apiKeyService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JsonMapper jsonMapper;

    @MockitoBean
    private SpcMapper spcMapper;

    // 테스트 자체는 트랜잭션을 사용하지 않아 API 요청의 실제 롤백 결과를 검증한다.
    @Test
    void SPC_저장에_실패하면_체결_단계와_제품까지_롤백된다() throws Exception {
        String apiKey = apiKeyService.registerKey("M01");
        String eventId = UUID.randomUUID().toString();
        String productId = "P-" + eventId;
        OffsetDateTime endedAt = OffsetDateTime.parse("2026-12-22T10:00:02+09:00");

        TighteningRunRequest request = new TighteningRunRequest(
                eventId, "M01", productId, 90001L, "L", "PRODUCTION", null,
                endedAt.minusSeconds(2), endedAt, "OK",
                new BigDecimal("1.406"), new BigDecimal("110"), new BigDecimal("2"),
                List.of(new StepRequest(1, "Tightening", "OK",
                        new BigDecimal("1.406"), new BigDecimal("110"), new BigDecimal("2")))
        );

        given(spcMapper.findLatestBaselines("S04_STANDARD", "L")).willReturn(List.of());
        given(spcMapper.findPreviousValues(any(TighteningRunRequest.class), eq("S04_STANDARD")))
                .willReturn(List.of());

        doAnswer(invocation -> {
            assertThat(count("SELECT COUNT(*) FROM product WHERE id = ?", productId)).isEqualTo(1);
            assertThat(count("SELECT COUNT(*) FROM tightening_run WHERE event_id = ?", eventId)).isEqualTo(1);
            assertThat(count("SELECT COUNT(*) FROM tightening_step WHERE run_id = ?", eventId)).isEqualTo(1);

            throw new DuplicateKeyException("SPC 평가 결과 저장 실패");
        }).when(spcMapper).insertEvaluations(eq(eventId), anyList());

        mockMvc.perform(post("/api/v1/ingest/runs")
                        .header("X-API-Key", apiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STATE_CONFLICT"));

        verify(spcMapper).insertEvaluations(eq(eventId), anyList());
        assertThat(count("SELECT COUNT(*) FROM product WHERE id = ?", productId)).isZero();
        assertThat(count("SELECT COUNT(*) FROM tightening_run WHERE event_id = ?", eventId)).isZero();
        assertThat(count("SELECT COUNT(*) FROM tightening_step WHERE run_id = ?", eventId)).isZero();
        assertThat(count("SELECT COUNT(*) FROM spc_evaluation WHERE run_id = ?", eventId)).isZero();
    }

    private int count(String sql, String id) {
        return jdbcTemplate.queryForObject(sql, Integer.class, id);
    }
}
