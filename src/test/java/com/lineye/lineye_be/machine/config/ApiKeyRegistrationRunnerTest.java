package com.lineye.lineye_be.machine.config;

import com.lineye.lineye_be.machine.service.ApiKeyService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class ApiKeyRegistrationRunnerTest {
    private final ApiKeyService service = mock(ApiKeyService.class);
    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withBean(ApiKeyService.class, () -> service)
            .withUserConfiguration(ApiKeyRegistrationRunner.class);

    @Test
    void local에서_쉼표로_지정한_설비를_한번에_등록한다() {
        var ids = List.of("M02", "M03", "M04", "M05", "M06", "M07", "M08");
        when(service.registerKeys(ids)).thenReturn(Map.of("M02", "test-key"));

        contextRunner.withPropertyValues("spring.profiles.active=local",
                "equipment.api-key.register-machine-id=M02,M03,M04,M05,M06,M07,M08")
                .run(context -> {
                    assertThat(context).hasSingleBean(ApiKeyRegistrationRunner.class);
                    context.getBean(ApiKeyRegistrationRunner.class).run();
                    verify(service).registerKeys(ids);
                });
    }

    @Test
    void 기존_단일_설비_등록_인자도_사용할_수_있다() {
        when(service.registerKeys(List.of("M01"))).thenReturn(Map.of("M01", "test-key"));

        contextRunner.withPropertyValues("spring.profiles.active=local",
                "equipment.api-key.register-machine-id=M01")
                .run(context -> {
                    context.getBean(ApiKeyRegistrationRunner.class).run();
                    verify(service).registerKeys(List.of("M01"));
                });
    }

    @Test
    void 등록_인자_없는_일반_실행에서는_키를_등록하지_않는다() {
        contextRunner.withPropertyValues("spring.profiles.active=local").run(context -> {
            assertThat(context).doesNotHaveBean(ApiKeyRegistrationRunner.class);
            verifyNoInteractions(service);
        });
    }

    @Test
    void local_프로필이_아니면_등록_인자가_있어도_키를_등록하지_않는다() {
        contextRunner.withPropertyValues("equipment.api-key.register-machine-id=M02")
                .run(context -> {
                    assertThat(context).doesNotHaveBean(ApiKeyRegistrationRunner.class);
                    verifyNoInteractions(service);
                });
    }
}
