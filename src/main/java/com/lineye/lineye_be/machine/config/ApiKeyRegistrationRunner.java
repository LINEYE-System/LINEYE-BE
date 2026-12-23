package com.lineye.lineye_be.machine.config;

import com.lineye.lineye_be.machine.service.ApiKeyService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.Arrays;

@Component
@Profile("local")
@ConditionalOnProperty(
        name = "equipment.api-key.register-machine-id"
)
public class ApiKeyRegistrationRunner implements CommandLineRunner {

    private final ApiKeyService apiKeyService;
    private final String machineIds;

    public ApiKeyRegistrationRunner(
            ApiKeyService apiKeyService,
            @Value("${equipment.api-key.register-machine-id}") String machineIds
    ) {
        this.apiKeyService = apiKeyService;
        this.machineIds = machineIds;
    }

    @Override
    public void run(String... args) {
        // 전부 등록된 뒤에만 출력한다. 중간에 실패하면 서비스 트랜잭션이 전체를 되돌린다.
        var registeredKeys = apiKeyService.registerKeys(Arrays.asList(machineIds.split(",", -1)));
        registeredKeys.forEach((machineId, apiKey) -> {
            System.out.println("[설비 API 키 등록 완료] " + machineId);
            System.out.println("API Key: " + apiKey);
        });
    }
}
