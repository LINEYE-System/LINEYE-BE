package com.lineye.lineye_be.ai.dto;

import java.util.List;

// AI가 돌려주는 답. 숫자 근거(evidence)는 AI에게 받지 않고 서버가 계산해 붙인다
public record AiAnswer(String summary, List<String> candidates, List<String> checks, List<String> limitations) {

    // AI가 목록을 빼먹어도 null 대신 빈 목록
    public AiAnswer {
        candidates = candidates == null ? List.of() : candidates;
        checks = checks == null ? List.of() : checks;
        limitations = limitations == null ? List.of() : limitations;
    }
}