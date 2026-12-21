package com.lineye.lineye_be.machine.config;

import com.lineye.lineye_be.machine.service.ApiKeyService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("local")
@ConditionalOnProperty(
        name = "equipment.api-key.register-machine-id"
)
public class ApiKeyRegistrationRunner implements CommandLineRunner {

    private final ApiKeyService apiKeyService;
    private final String machineId;

    public ApiKeyRegistrationRunner(
            ApiKeyService apiKeyService,
            @Value("${equipment.api-key.register-machine-id}") String machineId
    ) {
        this.apiKeyService = apiKeyService;
        this.machineId = machineId;
    }

    @Override
    public void run(String... args) {
        String apiKey = apiKeyService.registerKey(machineId);

        System.out.println("[설비 API 키 등록 완료] " + machineId);
        System.out.println("API Key: " + apiKey);
    }
}