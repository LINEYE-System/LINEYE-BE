package com.lineye.lineye_be.ai.service;

import com.lineye.lineye_be.ai.dto.AiAnswer;
import com.lineye.lineye_be.global.error.BusinessException;
import com.lineye.lineye_be.global.error.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.stereotype.Component;

import java.io.InterruptedIOException;

// GMS(OpenAI 호환)에 질문하고 답을 AiAnswer로 받는다. 실패는 AI_TIMEOUT(504) / AI_UPSTREAM(502)로 바꾼다
@Component
public class AnalysisAiClient {

    private static final Logger log = LoggerFactory.getLogger(AnalysisAiClient.class);

    private static final String SYSTEM = """
            너는 나사 체결 공정의 품질 분석 도우미다.
            - 사용자가 준 [근거 자료] JSON만 근거로 답한다. 자료에 없는 숫자나 사실을 지어내지 않는다.
            - 원인을 확정하지 말고 가능성으로 말한다. 설비를 직접 제어하라고 하지 않는다.
            - summary는 2~3문장, candidates(원인 후보)와 checks(권장 점검)는 각각 3개 이내로 쓴다.
            - limitations에는 자료의 한계(작업 수가 적음, 결측, 기준 없음 등)를 쓴다.
            - 모두 한국어로 쓴다.
            """;

    private final ChatClient chatClient;

    public AnalysisAiClient(ChatClient.Builder builder) {
        this.chatClient = builder.defaultSystem(SYSTEM).build();
    }

    public AiAnswer ask(String question, String contextJson) {
        AiAnswer answer;
        try {
            answer = chatClient.prompt()
                    // 근거 자료 JSON의 { }를 템플릿 자리로 읽지 않게 메시지 객체로 넘긴다
                    .messages(new UserMessage("[질문]\n" + question + "\n\n[근거 자료]\n" + contextJson))
                    .call()
                    .entity(AiAnswer.class);
        } catch (RuntimeException e) {
            log.warn("AI 호출 실패: {}", e.toString());
            throw new BusinessException(isTimeout(e) ? ErrorCode.AI_TIMEOUT : ErrorCode.AI_UPSTREAM);
        }
        if (answer == null || answer.summary() == null || answer.summary().isBlank()) {
            throw new BusinessException(ErrorCode.AI_UPSTREAM);
        }
        return answer;
    }

    // 예외 안쪽(원인)까지 따라가며 시간 초과인지 본다
    private static boolean isTimeout(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof InterruptedIOException || t.getClass().getSimpleName().contains("Timeout")) {
                return true;
            }
        }
        return false;
    }
}