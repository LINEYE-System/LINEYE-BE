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
class ResponseSubmitTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MemberMapper memberMapper;

    @Autowired
    private TokenService tokenService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Member author;
    private String authorToken;

    @BeforeEach
    void setUp() {
        author = createMember("sub01", Role.PRODUCTION);
        authorToken = tokenService.createAccessToken(author);
    }

    @Test
    void 초안을_제출하면_제출본이_저장되고_대응_건이_SUBMITTED가_된다() throws Exception {
        Long incidentId = insertIncident("IN_PROGRESS", 1);
        Long recordId = insertRecord(incidentId, "DRAFT", 0);

        submit(authorToken, recordId, 0)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.version").value(1));

        // 제출본: 제출 후 version과 그때의 내용
        Map<String, Object> submission = jdbcTemplate.queryForMap("""
                SELECT submitted_version, submitted_by, decision,
                       snapshot->>'$.alertId' AS alert_id, snapshot->>'$.title' AS title,
                       snapshot->>'$.authorName' AS author_name, JSON_TYPE(snapshot->'$.cause') AS cause_type
                FROM report_submission WHERE response_id = ?""", recordId);
        assertThat(submission.get("submitted_version")).isEqualTo(1);
        assertThat(((Number) submission.get("submitted_by")).longValue()).isEqualTo(author.getId());
        assertThat(submission.get("decision")).isNull();
        assertThat(submission.get("alert_id")).isEqualTo(String.valueOf(incidentId));
        assertThat(submission.get("title")).isEqualTo("점검 제목");
        assertThat(submission.get("author_name")).isEqualTo("제출테스트");
        assertThat(submission.get("cause_type")).isEqualTo("NULL");

        Map<String, Object> incident = jdbcTemplate.queryForMap(
                "SELECT status, version FROM incident WHERE id = ?", incidentId);
        assertThat(incident.get("status")).isEqualTo("SUBMITTED");
        assertThat(incident.get("version")).isEqualTo(2);

        // 한 번 더 제출하면 상태 충돌
        submit(authorToken, recordId, 1)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STATE_CONFLICT"));
    }

    @Test
    void 반려된_기록은_다시_제출할_수_있고_예전_version이면_409다() throws Exception {
        Long incidentId = insertIncident("REJECTED", 3);
        Long recordId = insertRecord(incidentId, "REJECTED", 2);

        submit(authorToken, recordId, 1)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("VERSION_CONFLICT"));

        submit(authorToken, recordId, 2)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.version").value(3));

        Integer submittedVersion = jdbcTemplate.queryForObject(
                "SELECT submitted_version FROM report_submission WHERE response_id = ?", Integer.class, recordId);
        assertThat(submittedVersion).isEqualTo(3);
        String incidentStatus = jdbcTemplate.queryForObject(
                "SELECT status FROM incident WHERE id = ?", String.class, incidentId);
        assertThat(incidentStatus).isEqualTo("SUBMITTED");
    }

    @Test
    void 작성자가_아니거나_품질_담당자면_403이고_아무것도_바뀌지_않는다() throws Exception {
        Long incidentId = insertIncident("IN_PROGRESS", 1);
        Long recordId = insertRecord(incidentId, "DRAFT", 0);
        String otherProducerToken = tokenService.createAccessToken(createMember("sub02", Role.PRODUCTION));
        String qualityToken = tokenService.createAccessToken(createMember("sub03", Role.QUALITY));

        submit(otherProducerToken, recordId, 0)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        submit(qualityToken, recordId, 0)
                .andExpect(status().isForbidden());

        Integer submissions = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM report_submission WHERE response_id = ?", Integer.class, recordId);
        assertThat(submissions).isZero();
        String incidentStatus = jdbcTemplate.queryForObject(
                "SELECT status FROM incident WHERE id = ?", String.class, incidentId);
        assertThat(incidentStatus).isEqualTo("IN_PROGRESS");
    }

    private Long insertIncident(String status, int version) {
        jdbcTemplate.update("""
                INSERT INTO incident (machine_id, status, assignee_id, first_at, last_at, version)
                VALUES ('M01', ?, ?, '2026-12-18 09:10:00+09:00', '2026-12-18 09:10:00+09:00', ?)""",
                status, author.getId(), version);
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private Long insertRecord(Long incidentId, String status, int version) {
        jdbcTemplate.update("""
                INSERT INTO response_record (incident_id, author_id, title, inspection_note, action_note, status, version)
                VALUES (?, ?, '점검 제목', '점검 내용', '조치 내용', ?, ?)""",
                incidentId, author.getId(), status, version);
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private ResultActions submit(String token, Long recordId, int version) throws Exception {
        return mockMvc.perform(post("/api/v1/responses/{id}/submit", recordId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":" + version + "}"));
    }

    private Member createMember(String loginId, Role role) {
        Member member = new Member();
        member.setLoginId(loginId);
        member.setPasswordHash("hash");
        member.setName("제출테스트");
        memberMapper.insert(member);
        jdbcTemplate.update("UPDATE member SET role = ? WHERE id = ?", role.name(), member.getId());
        member.setRole(role);
        return member;
    }
}