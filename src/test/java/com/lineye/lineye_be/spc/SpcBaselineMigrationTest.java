package com.lineye.lineye_be.spc;

import com.lineye.lineye_be.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = "spring.flyway.locations=classpath:db/migration,classpath:db/seed")
class SpcBaselineMigrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JsonMapper jsonMapper;

    @Test
    void 실제_기준값과_로컬_가상_기준값은_서로_다른_버전으로_저장된다() {
        var rows = jdbcTemplate.queryForList("""
                SELECT position, metric, sample_count, center_line, mr_mean,
                       i_ucl, i_lcl, mr_ucl, sample_manifest
                FROM spc_baseline
                WHERE program_key = 'S04_STANDARD' AND version = 2
                ORDER BY position, FIELD(metric, 'FINAL_TORQUE', 'FINAL_ANGLE', 'TOTAL_TIME')
                """);

        String[][] expected = {
                {"L", "FINAL_TORQUE", "1.404600", "0.004203", "1.415780", "1.393420", "0.013731"},
                {"L", "FINAL_ANGLE", "99.325000", "11.108696", "128.874130", "69.775870", "36.292109"},
                {"L", "TOTAL_TIME", "1.840000", "0.111594", "2.136841", "1.543159", "0.364578"},
                {"R", "FINAL_TORQUE", "1.403743", "0.003942", "1.414229", "1.393257", "0.012879"},
                {"R", "FINAL_ANGLE", "73.957143", "9.456522", "99.111491", "48.802795", "30.894457"},
                {"R", "TOTAL_TIME", "1.720000", "0.101449", "1.989855", "1.450145", "0.331435"}
        };

        List<String> columns = List.of("center_line", "mr_mean", "i_ucl", "i_lcl", "mr_ucl");
        assertThat(rows).hasSize(expected.length);

        for (int i = 0; i < expected.length; i++) {
            var row = rows.get(i);
            assertThat(row.get("position")).isEqualTo(expected[i][0]);
            assertThat(row.get("metric")).isEqualTo(expected[i][1]);
            assertThat(row.get("sample_count")).isEqualTo(70);

            for (int j = 0; j < columns.size(); j++) {
                assertThat((BigDecimal) row.get(columns.get(j)))
                        .isEqualByComparingTo(expected[i][j + 2]);
            }

            var manifest = jsonMapper.readTree((String) row.get("sample_manifest"));
            assertThat(manifest.get("sampleRunIds").size()).isEqualTo(70);
            assertThat(manifest.get("referenceProductIds").size()).isEqualTo(70);
            assertThat(manifest.get("evaluationProductIds").size()).isEqualTo(29);
            assertThat(manifest.get("excludedProductIds").size()).isEqualTo(1);
        }

        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM spc_baseline
                WHERE program_key = 'S04_STANDARD' AND version = 1
                """, Integer.class)).isEqualTo(6);
        assertThat(jdbcTemplate.queryForObject("""
                SELECT center_line FROM spc_baseline
                WHERE program_key = 'S04_STANDARD' AND position = 'L'
                  AND metric = 'FINAL_TORQUE' AND version = 1
                """, BigDecimal.class)).isEqualByComparingTo("1.404000");
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM spc_evaluation e
                JOIN spc_baseline b ON e.baseline_id = b.id
                JOIN tightening_run r ON e.run_id = r.event_id
                WHERE r.payload_hash = 'seed' AND b.version <> 1
                """, Integer.class)).isZero();
    }
}
