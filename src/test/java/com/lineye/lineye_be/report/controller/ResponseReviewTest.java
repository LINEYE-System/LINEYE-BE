package com.lineye.lineye_be.report.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.lineye.lineye_be.TestcontainersConfiguration;
import com.lineye.lineye_be.member.dto.Member;
import com.lineye.lineye_be.member.dto.Role;
import com.lineye.lineye_be.member.mapper.MemberMapper;
import com.lineye.lineye_be.member.service.TokenService;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ResponseReviewTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MemberMapper memberMapper;

    @Autowired
    private TokenService tokenService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Member author;
    private Member reviewer;
    private String reviewerToken;
    private Long incidentId;
    private Long recordId;

    // 제출된 기록 하나: 대응 건 SUBMITTED v2, 기록 SUBMITTED v1, 검토 대기 제출본 1개
    @BeforeEach
    void setUp() {
        author = createMember("rev01", Role.PRODUCTION);
        reviewer = createMember("rev02", Role.QUALITY);
        reviewerToken = tokenService.createAccessToken(reviewer);

        jdbcTemplate.update("""
                INSERT INTO incident (machine_id, status, assignee_id, first_at, last_at, version)
                VALUES ('M01', 'SUBMITTED', ?, '2026-12-18 09:10:00+09:00', '2026-12-18 09:10:00+09:00', 2)""",
                author.getId());
        incidentId = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        jdbcTemplate.update("""
                INSERT INTO response_record (incident_id, author_id, title, inspection_note, action_note, status, version)
                VALUES (?, ?, '점검 제목', '점검 내용', '조치 내용', 'SUBMITTED', 1)""",
                incidentId, author.getId());
        recordId = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        jdbcTemplate.update("""
                INSERT INTO report_submission (response_id, submitted_by, submitted_version, snapshot)
                VALUES (?, ?, 1, JSON_OBJECT('title', '점검 제목'))""", recordId, author.getId());
    }

    @Test
    void 승인하면_기록은_APPROVED_대응_건은_REVIEWED가_되고_제출본에_검토_결과가_남는다() throws Exception {
        review(reviewerToken, 1, "APPROVE", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.response.id").value(String.valueOf(recordId)))
                .andExpect(jsonPath("$.response.status").value("APPROVED"))
                .andExpect(jsonPath("$.response.version").value(2))
                .andExpect(jsonPath("$.incident.id").value(String.valueOf(incidentId)))
                .andExpect(jsonPath("$.incident.status").value("REVIEWED"))
                .andExpect(jsonPath("$.incident.version").value(3));

        Map<String, Object> submission = jdbcTemplate.queryForMap(
                "SELECT reviewed_by, decision, comment, reviewed_at FROM report_submission WHERE response_id = ?",
                recordId);
        assertThat(((Number) submission.get("reviewed_by")).longValue()).isEqualTo(reviewer.getId());
        assertThat(submission.get("decision")).isEqualTo("APPROVE");
        assertThat(submission.get("comment")).isNull();
        assertThat(submission.get("reviewed_at")).isNotNull();

        // 이미 검토한 기록은 다시 검토할 수 없다
        review(reviewerToken, 2, "REJECT", "다시 확인")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STATE_CONFLICT"));
    }

    @Test
    void 반려는_사유가_필요하고_예전_version이면_409다() throws Exception {
        review(reviewerToken, 1, "REJECT", " ")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("comment"));

        review(reviewerToken, 0, "REJECT", "원인 근거를 보완해 주세요.")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("VERSION_CONFLICT"));

        review(reviewerToken, 1, "REJECT", "원인 근거를 보완해 주세요.")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.response.status").value("REJECTED"))
                .andExpect(jsonPath("$.incident.status").value("REJECTED"));

        Map<String, Object> submission = jdbcTemplate.queryForMap(
                "SELECT decision, comment FROM report_submission WHERE response_id = ?", recordId);
        assertThat(submission.get("decision")).isEqualTo("REJECT");
        assertThat(submission.get("comment")).isEqualTo("원인 근거를 보완해 주세요.");
    }

    @Test
    void 생산_담당자는_검토할_수_없다() throws Exception {
        review(tokenService.createAccessToken(author), 1, "APPROVE", null)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        String recordStatus = jdbcTemplate.queryForObject(
                "SELECT status FROM response_record WHERE id = ?", String.class, recordId);
        assertThat(recordStatus).isEqualTo("SUBMITTED");
    }

    private ResultActions review(String token, int version, String decision, String comment) throws Exception {
        String body = comment == null
                ? "{\"version\":%d,\"decision\":\"%s\"}".formatted(version, decision)
                : "{\"version\":%d,\"decision\":\"%s\",\"comment\":\"%s\"}".formatted(version, decision, comment);
        return mockMvc.perform(post("/api/v1/responses/{id}/review", recordId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private Member createMember(String loginId, Role role) {
        Member member = new Member();
        member.setLoginId(loginId);
        member.setPasswordHash("hash");
        member.setName("검토테스트");
        memberMapper.insert(member);
        jdbcTemplate.update("UPDATE member SET role = ? WHERE id = ?", role.name(), member.getId());
        member.setRole(role);
        return member;
    }
}