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
}
