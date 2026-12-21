package com.lineye.lineye_be.report.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.lineye.lineye_be.TestcontainersConfiguration;
import com.lineye.lineye_be.member.dto.Member;
import com.lineye.lineye_be.member.dto.Role;
import com.lineye.lineye_be.member.mapper.MemberMapper;
import com.lineye.lineye_be.member.service.TokenService;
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
class ResponseUpdateTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MemberMapper memberMapper;

    @Autowired
    private TokenService tokenService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String authorToken;
    private String otherProducerToken;
    private String qualityToken;
    private Long recordId;

    // 작성자가 쓴 반려된(REJECTED, version 2) 기록
    @BeforeEach
    void setUp() {
        Member author = createMember("upd01", Role.PRODUCTION);
        authorToken = tokenService.createAccessToken(author);
        otherProducerToken = tokenService.createAccessToken(createMember("upd02", Role.PRODUCTION));
        qualityToken = tokenService.createAccessToken(createMember("upd03", Role.QUALITY));

        jdbcTemplate.update("""
                INSERT INTO incident (machine_id, status, assignee_id, first_at, last_at, version)
                VALUES ('M01', 'REJECTED', ?, '2026-12-18 09:10:00+09:00', '2026-12-18 09:10:00+09:00', 3)""",
                author.getId());
        Long incidentId = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        jdbcTemplate.update("""
                INSERT INTO response_record (incident_id, author_id, title, inspection_note, cause, action_note,
                                             status, created_at, updated_at, version)
                VALUES (?, ?, '처음 제목', '처음 점검', '처음 원인', '처음 조치', 'REJECTED',
                        '2026-12-18 10:00:00+09:00', '2026-12-18 10:00:00+09:00', 2)""",
                incidentId, author.getId());
        recordId = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    @Test
    void 반려된_기록을_고치면_내용이_바뀌고_version이_오르며_상태는_그대로다() throws Exception {
        update(authorToken, body(2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("고친 제목"))
                .andExpect(jsonPath("$.inspectionNote").value("고친 점검"))
                .andExpect(jsonPath("$.cause").isEmpty())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.version").value(3));

        String updatedAt = jdbcTemplate.queryForObject(
                "SELECT CAST(updated_at AS CHAR) FROM response_record WHERE id = ?", String.class, recordId);
        assertThat(updatedAt).doesNotStartWith("2026-12-18 10:00:00");

        // 화면이 예전 version(2)으로 한 번 더 보내면 충돌
        update(authorToken, body(2))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("VERSION_CONFLICT"));
    }

    @Test
    void 제출된_기록이면_409로_응답한다() throws Exception {
        // MyBatis가 먼저 읽기 전에 바꿔야 한다 (테스트 트랜잭션 안의 1차 캐시)
        jdbcTemplate.update("UPDATE response_record SET status = 'SUBMITTED' WHERE id = ?", recordId);

        update(authorToken, body(2))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STATE_CONFLICT"));
    }

    @Test
    void 작성자가_아니거나_품질_담당자면_403으로_응답한다() throws Exception {
        update(otherProducerToken, body(2))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        update(qualityToken, body(2))
                .andExpect(status().isForbidden());

        String title = jdbcTemplate.queryForObject(
                "SELECT title FROM response_record WHERE id = ?", String.class, recordId);
        assertThat(title).isEqualTo("처음 제목");
    }

    // cause는 보내지 않는다 → 빈 값으로 바뀐다
    private String body(int version) {
        return """
                {"version":%d,"title":"고친 제목","inspectionNote":"고친 점검","actionNote":"고친 조치"}"""
                .formatted(version);
    }

    private ResultActions update(String token, String body) throws Exception {
        return mockMvc.perform(patch("/api/v1/responses/{id}", recordId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private Member createMember(String loginId, Role role) {
        Member member = new Member();
        member.setLoginId(loginId);
        member.setPasswordHash("hash");
        member.setName("수정테스트");
        memberMapper.insert(member);
        jdbcTemplate.update("UPDATE member SET role = ? WHERE id = ?", role.name(), member.getId());
        member.setRole(role);
        return member;
    }
}