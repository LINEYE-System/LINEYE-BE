package com.lineye.lineye_be.spc.service;

import com.lineye.lineye_be.TestcontainersConfiguration;
import com.lineye.lineye_be.ingest.dto.StepRequest;
import com.lineye.lineye_be.ingest.dto.TighteningRunRequest;
import com.lineye.lineye_be.spc.dto.SpcEvaluationResult;
import com.lineye.lineye_be.spc.dto.SpcEvaluationResult.MetricEvaluation;
import com.lineye.lineye_be.spc.dto.SpcMetric;
import com.lineye.lineye_be.spc.dto.SpcStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@Transactional
class SpcServiceTest {

    private static final String PROGRAM = "S04_STANDARD";
    private static final OffsetDateTime AT = OffsetDateTime.parse("2026-12-23T09:00:10+09:00");

    @Autowired
    private SpcService spcService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void 최신_기준으로_첫_작업의_I_평가가_정상이면_MR_미평가여도_정상이다() {
        jdbcTemplate.update("""
                INSERT INTO spc_baseline (program_key, position, metric, version, sample_count,
                    center_line, mr_mean, i_ucl, i_lcl, mr_ucl, sample_manifest)
                VALUES ('S04_STANDARD', 'L', 'FINAL_TORQUE', 1, 10,
                    0.05, 0.01, 0.10, 0.00, 0.03, 'test')
                """);

        SpcEvaluationResult result = evaluate(1, "L", "PRODUCTION", null,
                "1.404600", "99.325000", "1.840000", PROGRAM);

        assertThat(result.status()).isEqualTo(SpcStatus.NORMAL);
        assertThat(result.evaluations()).extracting(MetricEvaluation::metric)
                .containsExactly(SpcMetric.FINAL_TORQUE, SpcMetric.FINAL_ANGLE, SpcMetric.TOTAL_TIME);
        assertThat(result.evaluations()).allSatisfy(item -> {
            assertThat(item.baselineId()).isEqualTo(baselineId("L", item.metric(), 2));
            assertThat(item.iSignal()).isEqualTo(SpcStatus.NORMAL);
            assertThat(item.mrSignal()).isEqualTo(SpcStatus.NOT_EVALUATED);
            assertThat(item.mrValue()).isNull();
        });
    }

    @Test
    void 오른쪽_체결은_오른쪽_기준값으로_판정한다() {
        SpcEvaluationResult result = evaluate(2, "R", "PRODUCTION", null,
                "1.403743", "55.0", "1.720000", PROGRAM);

        assertThat(result.status()).isEqualTo(SpcStatus.NORMAL);
        assertThat(metric(result, SpcMetric.FINAL_ANGLE).baselineId())
                .isEqualTo(baselineId("R", SpcMetric.FINAL_ANGLE, 2));
        assertThat(metric(result, SpcMetric.FINAL_ANGLE).iSignal()).isEqualTo(SpcStatus.NORMAL);
    }

    @ParameterizedTest
    @CsvSource({
            "1.393420,NORMAL",
            "1.415780,NORMAL",
            "1.393419,ABNORMAL",
            "1.415781,ABNORMAL",
            "1.4157804,NORMAL",
            "1.4157805,ABNORMAL"
    })
    void I_관리한계_경계값과_DB_정밀도로_판정한다(String torque, SpcStatus expected) {
        SpcEvaluationResult result = evaluate(1, "L", "PRODUCTION", null,
                torque, "99.325", "1.84", PROGRAM);

        assertThat(result.status()).isEqualTo(expected);
        assertThat(metric(result, SpcMetric.FINAL_TORQUE).iSignal()).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({
            "1.400000,1.413731,0.013731,NORMAL",
            "1.400000,1.413732,0.013732,ABNORMAL",
            "1.413732,1.400000,0.013732,ABNORMAL"
    })
    void MR은_절댓값으로_계산하고_상한_초과만_이상으로_판정한다(
            String previous, String current, String movingRange, SpcStatus expected
    ) {
        String runId = insertRun("M01", 1, "L", PROGRAM, "PRODUCTION", null);
        insertEvaluation(runId, SpcMetric.FINAL_TORQUE,
                baselineId("L", SpcMetric.FINAL_TORQUE, 2), previous);

        SpcEvaluationResult result = evaluate(3, "L", "PRODUCTION", null,
                current, "99.325", "1.84", PROGRAM);

        MetricEvaluation torque = metric(result, SpcMetric.FINAL_TORQUE);
        assertThat(torque.iSignal()).isEqualTo(SpcStatus.NORMAL);
        assertThat(torque.mrValue()).isEqualByComparingTo(movingRange);
        assertThat(torque.mrSignal()).isEqualTo(expected);
        assertThat(result.status()).isEqualTo(expected);
    }

    @Test
    void 세_측정_항목의_직전_평가값으로_MR을_각각_계산한다() {
        String runId = insertRun("M01", 1, "L", PROGRAM, "PRODUCTION", null);
        insertEvaluation(runId, SpcMetric.FINAL_TORQUE,
                baselineId("L", SpcMetric.FINAL_TORQUE, 2), "1.400");
        insertEvaluation(runId, SpcMetric.FINAL_ANGLE,
                baselineId("L", SpcMetric.FINAL_ANGLE, 2), "101");
        insertEvaluation(runId, SpcMetric.TOTAL_TIME,
                baselineId("L", SpcMetric.TOTAL_TIME, 2), "1.82");

        SpcEvaluationResult result = evaluate(3, "L", "PRODUCTION", null,
                "1.405", "100", "1.84", PROGRAM);

        assertThat(result.status()).isEqualTo(SpcStatus.NORMAL);
        assertThat(metric(result, SpcMetric.FINAL_TORQUE).mrValue()).isEqualByComparingTo("0.005");
        assertThat(metric(result, SpcMetric.FINAL_ANGLE).mrValue()).isEqualByComparingTo("1");
        assertThat(metric(result, SpcMetric.TOTAL_TIME).mrValue()).isEqualByComparingTo("0.02");
        assertThat(result.evaluations()).allSatisfy(item -> {
            assertThat(item.iSignal()).isEqualTo(SpcStatus.NORMAL);
            assertThat(item.mrSignal()).isEqualTo(SpcStatus.NORMAL);
        });
    }

    @Test
    void 필수_측정값이_없거나_기준값이_없으면_미평가다() {
        SpcEvaluationResult missingValue = evaluate(1, "L", "PRODUCTION", null,
                null, "99.325", "1.84", PROGRAM);

        assertThat(missingValue.status()).isEqualTo(SpcStatus.NOT_EVALUATED);
        MetricEvaluation torque = metric(missingValue, SpcMetric.FINAL_TORQUE);
        assertThat(torque.value()).isNull();
        assertThat(torque.iSignal()).isEqualTo(SpcStatus.NOT_EVALUATED);
        assertThat(torque.mrSignal()).isEqualTo(SpcStatus.NOT_EVALUATED);
        assertThat(torque.reason()).isEqualTo("측정값 결측");

        SpcEvaluationResult missingBaseline = evaluate(1, "L", "PRODUCTION", null,
                "1.40", "99.325", "1.84", "UNREGISTERED_PROGRAM");

        assertThat(missingBaseline.status()).isEqualTo(SpcStatus.NOT_EVALUATED);
        assertThat(missingBaseline.evaluations()).allSatisfy(item -> {
            assertThat(item.baselineId()).isNull();
            assertThat(item.iSignal()).isEqualTo(SpcStatus.NOT_EVALUATED);
            assertThat(item.mrSignal()).isEqualTo(SpcStatus.NOT_EVALUATED);
            assertThat(item.reason()).isEqualTo("SPC 기준값 없음");
        });
    }

    @Test
    void 미평가_항목이_있어도_다른_항목이_이상이면_전체_상태는_이상이다() {
        SpcEvaluationResult result = evaluate(1, "L", "PRODUCTION", null,
                "1.42", null, "1.84", PROGRAM);

        assertThat(result.status()).isEqualTo(SpcStatus.ABNORMAL);
        assertThat(metric(result, SpcMetric.FINAL_TORQUE).iSignal()).isEqualTo(SpcStatus.ABNORMAL);
        assertThat(metric(result, SpcMetric.FINAL_ANGLE).iSignal()).isEqualTo(SpcStatus.NOT_EVALUATED);
    }

    @ParameterizedTest
    @CsvSource({
            "M02,1,L,S04_STANDARD",
            "M01,1,R,S04_STANDARD",
            "M01,1,L,OTHER_PROGRAM",
            "M01,2,L,S04_STANDARD"
    })
    void 설비_위치_프로그램_순번이_일치하지_않으면_MR을_평가하지_않는다(
            String machineId, long sequence, String position, String programKey
    ) {
        String runId = insertRun(machineId, sequence, position, programKey, "PRODUCTION", null);
        insertEvaluation(runId, SpcMetric.FINAL_TORQUE,
                baselineId("L", SpcMetric.FINAL_TORQUE, 2), "1.40");

        assertMrUnavailable(evaluate(3, "L", "PRODUCTION", null,
                "1.405", "99.325", "1.84", PROGRAM));
    }

    @Test
    void 직전_기준값이_다르거나_측정값이_없으면_MR을_평가하지_않는다() {
        jdbcTemplate.update("""
                INSERT INTO spc_baseline (program_key, position, metric, version, sample_count,
                    center_line, mr_mean, i_ucl, i_lcl, mr_ucl, sample_manifest)
                VALUES ('S04_STANDARD', 'L', 'FINAL_TORQUE', 1, 10,
                    1.4, 0.01, 1.43, 1.37, 0.03, 'test')
                """);
        String runId = insertRun("M01", 1, "L", PROGRAM, "PRODUCTION", null);
        insertEvaluation(runId, SpcMetric.FINAL_TORQUE,
                baselineId("L", SpcMetric.FINAL_TORQUE, 1), "1.40");
        insertEvaluation(runId, SpcMetric.FINAL_ANGLE,
                baselineId("L", SpcMetric.FINAL_ANGLE, 2), null);

        SpcEvaluationResult result = evaluate(3, "L", "PRODUCTION", null,
                "1.405", "99.325", "1.84", PROGRAM);

        assertMrUnavailable(result);
        assertThat(metric(result, SpcMetric.FINAL_ANGLE).mrSignal())
                .isEqualTo(SpcStatus.NOT_EVALUATED);
        assertThat(metric(result, SpcMetric.FINAL_ANGLE).mrValue()).isNull();
    }

    @Test
    void 정규_생산과_시험_가동_사이에서는_MR을_평가하지_않는다() {
        String runId = insertRun("M01", 1, "L", PROGRAM, "PRODUCTION", null);
        insertEvaluation(runId, SpcMetric.FINAL_TORQUE,
                baselineId("L", SpcMetric.FINAL_TORQUE, 2), "1.40");
        Long sessionId = insertTestSession(insertIncident());

        assertMrUnavailable(evaluate(3, "L", "TEST", sessionId,
                "1.405", "99.325", "1.84", PROGRAM));
    }

    @Test
    void 시험_가동은_동일한_시험_세션의_직전_값만_사용한다() {
        Long incidentId = insertIncident();
        Long sessionId = insertTestSession(incidentId);
        Long otherSessionId = insertTestSession(incidentId);
        String runId = insertRun("M01", 1, "L", PROGRAM, "TEST", sessionId);
        insertEvaluation(runId, SpcMetric.FINAL_TORQUE,
                baselineId("L", SpcMetric.FINAL_TORQUE, 2), "1.40");

        SpcEvaluationResult sameSession = evaluate(3, "L", "TEST", sessionId,
                "1.405", "99.325", "1.84", PROGRAM);
        assertThat(metric(sameSession, SpcMetric.FINAL_TORQUE).mrValue())
                .isEqualByComparingTo("0.005");
        assertThat(metric(sameSession, SpcMetric.FINAL_TORQUE).mrSignal())
                .isEqualTo(SpcStatus.NORMAL);

        assertMrUnavailable(evaluate(3, "L", "TEST", otherSessionId,
                "1.405", "99.325", "1.84", PROGRAM));
    }

    private void assertMrUnavailable(SpcEvaluationResult result) {
        MetricEvaluation torque = metric(result, SpcMetric.FINAL_TORQUE);
        assertThat(result.status()).isEqualTo(SpcStatus.NORMAL);
        assertThat(torque.iSignal()).isEqualTo(SpcStatus.NORMAL);
        assertThat(torque.mrValue()).isNull();
        assertThat(torque.mrSignal()).isEqualTo(SpcStatus.NOT_EVALUATED);
    }

    private MetricEvaluation metric(SpcEvaluationResult result, SpcMetric metric) {
        return result.evaluations().stream()
                .filter(item -> item.metric() == metric)
                .findFirst()
                .orElseThrow();
    }

    private SpcEvaluationResult evaluate(
            long sequence, String position, String mode, Long sessionId,
            String torque, String angle, String time, String programKey
    ) {
        String runId = UUID.randomUUID().toString();
        TighteningRunRequest request = new TighteningRunRequest(
                runId, "M01", "P-" + runId, sequence, position, mode, sessionId,
                AT.minusSeconds(2), AT, "OK",
                decimal(torque), decimal(angle), decimal(time),
                List.of(new StepRequest(1, "Tightening", "OK",
                        decimal(torque), decimal(angle), decimal(time)))
        );
        return spcService.evaluate(request, programKey);
    }

    private Long baselineId(String position, SpcMetric metric, int version) {
        return jdbcTemplate.queryForObject("""
                SELECT id FROM spc_baseline
                WHERE program_key = 'S04_STANDARD' AND position = ? AND metric = ? AND version = ?
                """, Long.class, position, metric.name(), version);
    }

    private String insertRun(
            String machineId, long sequence, String position,
            String programKey, String mode, Long sessionId
    ) {
        String runId = UUID.randomUUID().toString();
        String productId = "P-" + runId;
        jdbcTemplate.update("""
                INSERT INTO product (id, machine_id, mode, test_session_id)
                VALUES (?, ?, ?, ?)
                """, productId, machineId, mode, sessionId);

        jdbcTemplate.update("""
                INSERT INTO tightening_run (
                    event_id, machine_id, product_id, sequence, position, mode, test_session_id,
                    program_key, started_at, ended_at, result, spc_status, payload_hash
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'OK', 'NORMAL', 'test')
                """, runId, machineId, productId, sequence, position, mode, sessionId,
                programKey, AT.minusSeconds(4), AT.minusSeconds(2));
        return runId;
    }

    private void insertEvaluation(String runId, SpcMetric metric, Long baselineId, String value) {
        String signal = value == null ? "NOT_EVALUATED" : "NORMAL";
        jdbcTemplate.update("""
                INSERT INTO spc_evaluation
                    (run_id, metric, baseline_id, value, i_signal, mr_signal)
                VALUES (?, ?, ?, ?, ?, 'NOT_EVALUATED')
                """, runId, metric.name(), baselineId, decimal(value), signal);
    }

    private Long insertTestSession(Long incidentId) {
        jdbcTemplate.update("""
                INSERT INTO member (login_id, password_hash, name, role)
                VALUES (?, 'test-hash', 'SPC 시험 담당자', 'QUALITY')
                """, UUID.randomUUID().toString());
        Long memberId = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        jdbcTemplate.update("""
                INSERT INTO test_session (machine_id, incident_id, requested_by)
                VALUES ('M01', ?, ?)
                """, incidentId, memberId);
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private Long insertIncident() {
        jdbcTemplate.update("""
                INSERT INTO incident (machine_id, first_at, last_at)
                VALUES ('M01', ?, ?)
                """, AT, AT);
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private BigDecimal decimal(String value) {
        return value == null ? null : new BigDecimal(value);
    }
}
