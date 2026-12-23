package com.lineye.lineye_be.ai.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.lineye.lineye_be.TestcontainersConfiguration;
import com.lineye.lineye_be.ai.dto.AnalysisContext;
import com.lineye.lineye_be.ai.dto.AnalysisContext.MetricSummary;
import com.lineye.lineye_be.ai.dto.AnalysisResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.UUID;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@Transactional
class AnalysisContextCollectorTest {

    @Autowired
    private AnalysisContextCollector collector;

    @Autowired
    private JsonMapper jsonMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    // M06 왼쪽: 정상(11) → 토크 이탈(12) → 최종 단계 전 실패(13), 오른쪽(14)은 범위 밖
    @BeforeEach
    void setUp() {
        jdbcTemplate.update("UPDATE machine SET program_key = 'S04_TEST' WHERE id = 'M06'");
        insertBaseline("FINAL_TORQUE", 1.404, 1.42395, 1.38405, 0.024503);
        insertBaseline("FINAL_ANGLE", 110.2, 111.796, 108.604, 1.9602);
        insertBaseline("TOTAL_TIME", 1.805, 1.83692, 1.77308, 0.039204);

        insertRun(11, "L", "OK", 1.400, 110.0, 1.80, "2026-12-18 09:00:00+09:00");
        String abnormal = insertRun(12, "L", "OK", 1.450, 110.4, 1.81, "2026-12-18 09:01:00+09:00");
        String failed = insertRun(13, "L", "NOK", null, null, 1.95, "2026-12-18 09:02:00+09:00");
        insertRun(14, "R", "OK", 1.900, 120.0, 3.00, "2026-12-18 09:03:00+09:00");

        insertStep(abnormal, 1, "Finding", "OK", 0.130);
        insertStep(abnormal, 4, "Tightening", "OK", 1.450);
        insertStep(failed, 1, "Finding", "OK", 0.150);
        insertStep(failed, 2, "Thread forming", "NOK", 0.600);
        jdbcTemplate.update("""
                INSERT INTO spc_evaluation (run_id, metric, value, mr_value, i_signal, mr_signal)
                VALUES (?, 'FINAL_TORQUE', 1.45, 0.05, 'ABNORMAL', 'ABNORMAL')""", abnormal);

        // 끝난 대응 건의 승인 기록(이력)과 지금 대응 건의 경보 2개
        Long author = insertMember();
        Long closed = insertIncident("CLOSED");
        jdbcTemplate.update("""
                        INSERT INTO response_record (incident_id, author_id, title, inspection_note, cause, action_note, status)
                        VALUES (?, ?, '비트 교체', '마모 확인', '비트 마모', '비트 교체 후 시험 체결', 'APPROVED')""",
                closed, author);
        Long open = insertIncident("NEW");
        jdbcTemplate.update("""
                        INSERT INTO alert (incident_id, run_id, type, metrics, occurred_at)
                        VALUES (?, ?, 'SPC', JSON_ARRAY('FINAL_TORQUE'), '2026-12-18 09:01:00+09:00'),
                               (?, ?, 'NOK', JSON_ARRAY(), '2026-12-18 09:02:00+09:00')""",
                open, abnormal, open, failed);
    }

    @Test
    void 최근_작업_limit건의_지표_단계_경보_이력을_모으고_숫자_근거를_계산한다() {
        AnalysisContext context = collector.collect("M06", "L", 2, 31L);

        assertThat(context.incidentId()).isEqualTo("31");
        assertThat(context.runCount()).isEqualTo(2);
        assertThat(context.runs()).extracting(AnalysisContext.RunItem::sequence).containsExactly(12L, 13L);

        MetricSummary torque = context.metrics().get(0);
        assertThat(torque.metric()).isEqualTo("FINAL_TORQUE");
        assertThat(torque.baseline().ucl()).isEqualTo(1.42395);
        assertThat(torque.recent()).isEqualTo(new AnalysisContext.Recent(1, 1, 1.45, 1.45, 1.45, 1, 1));

        assertThat(context.steps()).extracting(AnalysisContext.StepSummary::stepNo).containsExactly(1, 2, 4);
        assertThat(context.steps().get(0).count()).isEqualTo(2);
        assertThat(context.steps().get(0).torqueMean()).isEqualTo(0.14);
        assertThat(context.steps().get(1).nokCount()).isEqualTo(1);
        assertThat(context.alerts()).extracting(AnalysisContext.AlertItem::type).containsExactly("SPC", "NOK");
        assertThat(context.history()).extracting(AnalysisContext.HistoryItem::cause).containsExactly("비트 마모");

        List<AnalysisResult.Evidence> evidence = collector.evidence(context);
        assertThat(evidence.get(0)).isEqualTo(
                new AnalysisResult.Evidence("FINAL_TORQUE", 1.404, 1.45, "관리한계 이탈 1건, MR 이상 1건, 결측 1건"));
        assertThat(evidence.get(2).note()).isEqualTo("기준 안");

        // DB에 저장될 JSON 모양(글자로 쓴 뒤 다시 읽음): 칸 이름과 경보 metrics 배열
        JsonNode json = jsonMapper.readTree(jsonMapper.writeValueAsString(context));
        assertThat(json.path("metrics").get(0).path("recent").path("iAbnormal").asInt()).isEqualTo(1);
        assertThat(json.path("alerts").get(0).path("metrics").get(0).asString()).isEqualTo("FINAL_TORQUE");
        assertThat(json.path("alerts").get(1).path("metrics").isEmpty()).isTrue();
    }

    @Test
    void 작업이_없으면_빈_목록이고_근거는_최근_값_없음이다() {
        AnalysisContext context = collector.collect("M07", "L", 50, null);

        assertThat(context.incidentId()).isNull();
        assertThat(context.runCount()).isZero();
        assertThat(context.metrics()).hasSize(3);
        assertThat(context.metrics().get(0).recent().mean()).isNull();
        assertThat(context.steps()).isEmpty();
        assertThat(context.alerts()).isEmpty();
        assertThat(collector.evidence(context)).extracting(AnalysisResult.Evidence::note)
                .containsOnly("최근 값 없음");
    }

    private void insertBaseline(String metric, double cl, double ucl, double lcl, double mrUcl) {
        jdbcTemplate.update("""
                        INSERT INTO spc_baseline (program_key, position, metric, version, sample_count, center_line,
                                                  mr_mean, i_ucl, i_lcl, mr_ucl, sample_manifest)
                        VALUES ('S04_TEST', 'L', ?, 1, 200, ?, 0.01, ?, ?, ?, 'test')""",
                metric, cl, ucl, lcl, mrUcl);
    }

    private String insertRun(long sequence, String position, String result, Double torque, Double angle,
                             Double time, String at) {
        String productId = "AI-CTX-" + sequence;
        jdbcTemplate.update("INSERT INTO product (id, machine_id) VALUES (?, 'M06')", productId);
        String runId = UUID.randomUUID().toString();
        jdbcTemplate.update("""
                        INSERT INTO tightening_run (event_id, machine_id, product_id, sequence, position, mode, program_key,
                                                    started_at, ended_at, result, final_torque_nm, final_angle_deg,
                                                    total_time_sec, spc_status, payload_hash)
                        VALUES (?, 'M06', ?, ?, ?, 'PRODUCTION', 'S04_TEST', ?, ?, ?, ?, ?, ?, 'NORMAL', 'test')""",
                runId, productId, sequence, position, at, at, result, torque, angle, time);
        return runId;
    }

    private void insertStep(String runId, int stepNo, String name, String result, double torque) {
        jdbcTemplate.update("""
                INSERT INTO tightening_step (run_id, step_no, name, result, torque_nm, angle_deg, time_sec)
                VALUES (?, ?, ?, ?, ?, 100, 0.1)""", runId, stepNo, name, result, torque);
    }

    private Long insertIncident(String status) {
        jdbcTemplate.update("""
                INSERT INTO incident (machine_id, status, first_at, last_at)
                VALUES ('M06', ?, '2026-12-18 08:00:00+09:00', '2026-12-18 08:00:00+09:00')""", status);
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private Long insertMember() {
        jdbcTemplate.update("INSERT INTO member (login_id, password_hash, name) VALUES ('ctx01', 'hash', '근거테스트')");
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }
}