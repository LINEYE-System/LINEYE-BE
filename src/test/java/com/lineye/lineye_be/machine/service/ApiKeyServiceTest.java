package com.lineye.lineye_be.machine.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.lineye.lineye_be.TestcontainersConfiguration;
import com.lineye.lineye_be.global.error.BusinessException;
import com.lineye.lineye_be.global.error.ErrorCode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;

import java.util.List;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@Transactional
class ApiKeyServiceTest {

    @Autowired
    private ApiKeyService apiKeyService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void 해시는_SHA256의_64자리_16진수다() {
        assertThat(apiKeyService.hash("abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }

    @Test
    void 키를_등록하면_원문_대신_해시가_저장되고_해당_설비로_인증된다() {
        String apiKey = apiKeyService.registerKey("M01");

        String storedHash = jdbcTemplate.queryForObject(
                "SELECT api_key_hash FROM machine WHERE id = ?", String.class, "M01");

        assertThat(storedHash)
                .hasSize(64)
                .isNotEqualTo(apiKey)
                .isEqualTo(apiKeyService.hash(apiKey));
        assertThat(apiKeyService.authenticate(apiKey)).isEqualTo("M01");
    }

    @Test
    void 키를_재발급하면_이전_키는_인증되지_않고_새_키만_인증된다() {
        String previousKey = apiKeyService.registerKey("M01");
        String newKey = apiKeyService.registerKey("M01");

        assertThat(newKey).isNotEqualTo(previousKey);
        assertThat(apiKeyService.authenticate(newKey)).isEqualTo("M01");
        assertThatThrownBy(() -> apiKeyService.authenticate(previousKey))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.UNAUTHENTICATED));
    }

    @Test
    void 등록되지_않은_설비에는_키를_발급할_수_없다() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> apiKeyService.registerKey("M99"))
                .withMessage("등록된 설비를 찾을 수 없습니다: M99");
    }

    @Test
    void M02부터_M08까지_한번에_등록하고_M01의_기존_키는_유지한다() {
        String m01Key = apiKeyService.registerKey("M01");
        List<String> ids = List.of("M02", "M03", "M04", "M05", "M06", "M07", "M08");

        var keys = apiKeyService.registerKeys(ids);

        assertThat(keys.keySet()).containsExactlyElementsOf(ids);
        assertThat(keys.values()).doesNotHaveDuplicates();
        keys.forEach((id, key) -> {
            assertThat(apiKeyService.authenticate(key)).isEqualTo(id);
            assertThat(storedHash(id)).isEqualTo(apiKeyService.hash(key));
        });
        assertThat(apiKeyService.authenticate(m01Key)).isEqualTo("M01");
    }

    @Test
    void 빈_목록이나_빈_ID나_공백을_제거한_중복_ID는_등록전에_거부한다() {
        String previousKey = apiKeyService.registerKey("M02");

        assertThatIllegalArgumentException().isThrownBy(() -> apiKeyService.registerKeys(List.of()));
        assertThatIllegalArgumentException().isThrownBy(() -> apiKeyService.registerKeys(List.of("M02", " ")));
        assertThatIllegalArgumentException().isThrownBy(() -> apiKeyService.registerKeys(List.of("M02", " M02 ")));

        assertThat(apiKeyService.authenticate(previousKey)).isEqualTo("M02");
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void 뒤쪽_설비가_존재하지_않으면_앞쪽_설비의_키_변경도_롤백한다() {
        String previousHash = storedHash("M02");
        try {
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> apiKeyService.registerKeys(List.of("M02", "M99")))
                    .withMessage("등록된 설비를 찾을 수 없습니다: M99");

            assertThat(storedHash("M02")).isEqualTo(previousHash);
        } finally {
            jdbcTemplate.update("UPDATE machine SET api_key_hash = ? WHERE id = ?", previousHash, "M02");
        }
    }

    private String storedHash(String machineId) {
        return jdbcTemplate.queryForObject(
                "SELECT api_key_hash FROM machine WHERE id = ?", String.class, machineId);
    }
}
