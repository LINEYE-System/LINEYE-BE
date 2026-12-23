package com.lineye.lineye_be.machine.service;

import com.lineye.lineye_be.global.error.BusinessException;
import com.lineye.lineye_be.global.error.ErrorCode;
import com.lineye.lineye_be.machine.mapper.MachineMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Collections;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

@Service
public class ApiKeyService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private final MachineMapper machineMapper;


    public ApiKeyService(MachineMapper machineMapper) {
        this.machineMapper = machineMapper;
    }

    public String createKey() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);

        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(bytes);
    }

    public String hash(String apiKey) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(apiKey.getBytes(StandardCharsets.UTF_8));

            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(
                    "SHA-256을 사용할 수 없습니다.",
                    e
            );
        }
    }

    @Transactional
    public Map<String, String> registerKeys(List<String> machineIds) {
        if (machineIds == null || machineIds.isEmpty()) {
            throw new IllegalArgumentException("키를 등록할 설비 ID가 필요합니다.");
        }

        // 먼저 입력 전체를 검증해서 같은 설비에 키를 두 번 발급하지 않는다.
        var uniqueIds = new LinkedHashSet<String>();
        for (String machineId : machineIds) {
            if (machineId == null || machineId.isBlank()) {
                throw new IllegalArgumentException("빈 설비 ID를 지정할 수 없습니다.");
            }
            String normalizedId = machineId.trim();
            if (!uniqueIds.add(normalizedId)) {
                throw new IllegalArgumentException("설비 ID가 중복되었습니다: " + normalizedId);
            }
        }

        var registeredKeys = new LinkedHashMap<String, String>();
        for (String machineId : uniqueIds) {
            registeredKeys.put(machineId, registerKey(machineId));
        }
        return Collections.unmodifiableMap(registeredKeys);
    }

    @Transactional
    public String registerKey(String machineId) {
        String apiKey = createKey();
        String apiKeyHash = hash(apiKey);

        int updated = machineMapper.updateApiKeyHash(machineId, apiKeyHash);

        if(updated != 1) {
            throw new IllegalArgumentException(
                    "등록된 설비를 찾을 수 없습니다: " + machineId
            );
        }

        return apiKey;
    }

    @Transactional(readOnly = true)
    public String authenticate(String apiKey) {
        if(apiKey == null || apiKey.isBlank()) {
            throw new BusinessException(
                    ErrorCode.UNAUTHENTICATED,
                    "API Key가 필요합니다."
            );
        }

        String apiKeyHash = hash(apiKey);

        return machineMapper.findIdByApiKeyHash(apiKeyHash)
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.UNAUTHENTICATED,
                        "API Key가 올바르지 않습니다."
                ));
    }

    public void validateMachineAccess(
            String authenticatedMachineId,
            String requestedMachineId
    ) {
        if (requestedMachineId == null || requestedMachineId.isBlank()) {
            throw BusinessException.invalidField(
                    "machineId",
                    "설비 ID가 필요합니다."
            );
        }

        if (!authenticatedMachineId.equals(requestedMachineId)) {
            throw new BusinessException(
                    ErrorCode.FORBIDDEN,
                    "인증된 설비와 요청 대상 설비가 다릅니다."
            );
        }
    }
}
