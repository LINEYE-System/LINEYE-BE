package com.lineye.lineye_be.machine.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.lineye.lineye_be.TestcontainersConfiguration;
import com.lineye.lineye_be.machine.service.ApiKeyService;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Import({TestcontainersConfiguration.class, ApiKeyAuthenticationFilterTest.TestCommandController.class})
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ApiKeyAuthenticationFilterTest {

    private static final String COMMANDS_PATH = "/api/v1/ingest/commands";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ApiKeyService apiKeyService;

    @Autowired
    private JwtEncoder jwtEncoder;

    private String m01ApiKey;
    private String m02ApiKey;

    @BeforeEach
    void setUp() {
        // 실제 개발 DB의 키와 무관하게 테스트 컨테이너 안에서만 발급한다.
        m01ApiKey = apiKeyService.registerKey("M01");
        m02ApiKey = apiKeyService.registerKey("M02");
    }

    @Test
    void 키가_없으면_401_공통형식으로_응답한다() throws Exception {
        mockMvc.perform(commandsRequest("M01"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
                .andExpect(jsonPath("$.message").value("API Key가 필요합니다."))
                .andExpect(jsonPath("$.fieldErrors").isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\t"})
    void 키가_비어_있거나_공백이면_401로_응답한다(String apiKey) throws Exception {
        mockMvc.perform(commandsRequest("M01").header("X-API-Key", apiKey))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
                .andExpect(jsonPath("$.message").value("API Key가 필요합니다."));
    }

    @Test
    void 등록되지_않은_키이면_401로_응답한다() throws Exception {
        mockMvc.perform(commandsRequest("M01").header("X-API-Key", "unregistered-test-key"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
                .andExpect(jsonPath("$.message").value("API Key가 올바르지 않습니다."));
    }

    @Test
    void M01_키는_M01과_설비_권한으로_인증되고_세션을_만들지_않는다() throws Exception {
        mockMvc.perform(commandsRequest("M01").header("X-API-Key", m01ApiKey))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authenticatedMachineId").value("M01"))
                .andExpect(jsonPath("$.requestedMachineId").value("M01"))
                .andExpect(jsonPath("$.authorities[0]").value("ROLE_MACHINE"))
                .andExpect(jsonPath("$.authorities.length()").value(1))
                .andExpect(result -> assertThat(result.getRequest().getSession(false)).isNull());
    }

    @Test
    void M02_키는_M02로_식별된다() throws Exception {
        mockMvc.perform(commandsRequest("M02").header("X-API-Key", m02ApiKey))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authenticatedMachineId").value("M02"))
                .andExpect(jsonPath("$.requestedMachineId").value("M02"));
    }

    @ParameterizedTest
    @CsvSource({"M01,M02", "M02,M01"})
    void 다른_설비의_명령을_조회하면_403으로_응답한다(
            String authenticatedMachineId, String requestedMachineId) throws Exception {
        String apiKey = "M01".equals(authenticatedMachineId) ? m01ApiKey : m02ApiKey;

        mockMvc.perform(commandsRequest(requestedMachineId).header("X-API-Key", apiKey))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"))
                .andExpect(jsonPath("$.message").value("인증된 설비와 요청 대상 설비가 다릅니다."))
                .andExpect(jsonPath("$.fieldErrors").isEmpty());
    }

    @Test
    void 대상_설비_ID가_없으면_400으로_응답한다() throws Exception {
        mockMvc.perform(commandsRequest().header("X-API-Key", m01ApiKey))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("machineId"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\t"})
    void 대상_설비_ID가_비어_있거나_공백이면_400으로_응답한다(String machineId) throws Exception {
        mockMvc.perform(commandsRequest(machineId).header("X-API-Key", m01ApiKey))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("machineId"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"M01", "M02"})
    void 대상_설비_ID를_여러_번_지정하면_400으로_응답한다(String secondMachineId) throws Exception {
        mockMvc.perform(commandsRequest("M01", secondMachineId).header("X-API-Key", m01ApiKey))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("machineId"));
    }

    @Test
    void 인증에_성공했어도_다음_요청에서_키를_생략하면_401로_응답한다() throws Exception {
        mockMvc.perform(commandsRequest("M01").header("X-API-Key", m01ApiKey))
                .andExpect(status().isOk());

        mockMvc.perform(commandsRequest("M01"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void 회원_JWT가_있어도_설비_API_키가_없으면_401로_응답한다() throws Exception {
        mockMvc.perform(commandsRequest("M01")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + issueMemberToken()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
                .andExpect(jsonPath("$.message").value("API Key가 필요합니다."));
    }

    @Test
    void 설비_키로는_회원용_API에_접근할_수_없다() throws Exception {
        mockMvc.perform(get("/api/v1/not-exists").header("X-API-Key", m01ApiKey))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void 설비_API는_회원_JWT_헤더가_잘못돼도_정상_API_키로_인증한다() throws Exception {
        mockMvc.perform(commandsRequest("M01")
                        .header("X-API-Key", m01ApiKey)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid-member-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authenticatedMachineId").value("M01"));
    }

    private MockHttpServletRequestBuilder commandsRequest(String... machineIds) {
        // 필터의 getServletPath()가 실제 서버 요청과 같은 값을 읽도록 지정한다.
        MockHttpServletRequestBuilder request = get(COMMANDS_PATH).servletPath(COMMANDS_PATH);
        if (machineIds.length > 0) {
            request.param("machineId", machineIds);
        }
        return request;
    }

    private String issueMemberToken() {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject("1")
                .claim("role", "QUALITY")
                .issuedAt(now)
                .expiresAt(now.plusSeconds(900))
                .build();
        return jwtEncoder.encode(JwtEncoderParameters.from(claims)).getTokenValue();
    }

    // 인증 통과 여부와 실제 주체를 확인한다. 이 테스트에서만 명시적으로 등록한다.
    @TestComponent
    @RestController
    static class TestCommandController {

        @GetMapping(COMMANDS_PATH)
        public Map<String, Object> commands(
                @RequestParam("machineId") String machineId, Authentication authentication) {
            return Map.of(
                    "authenticatedMachineId", authentication.getName(),
                    "requestedMachineId", machineId,
                    "authorities", authentication.getAuthorities().stream()
                            .map(GrantedAuthority::getAuthority).toList());
        }
    }
}
