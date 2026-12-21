package com.lineye.lineye_be.report.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ResponseDeleteTest {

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

    // 작성자가 쓴 작성 중(DRAFT, version 0) 기록
    @BeforeEach
    void setUp() {
        Member author = createMember("del01", Role.PRODUCTION);
        authorToken = tokenService.createAccessToken(author);
        otherProducerToken = tokenService.createAccessToken(createMember("del02", Role.PRODUCTION));
        qualityToken = tokenService.createAccessToken(createMember("del03", Role.QUALITY));

        jdbcTemplate.update("""
                INSERT INTO incident (machine_id, status, assignee_id, first_at, last_at, version)
                VALUES ('M01', 'IN_PROGRESS', ?, '2026-12-18 09:10:00+09:00', '2026-12-18 09:10:00+09:00', 1)""",
                author.getId());
        Long incidentId = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        jdbcTemplate.update("""
                INSERT INTO response_record (incident_id, author_id, title, inspection_note, action_note)
                VALUES (?, ?, '초안', '점검', '조치')""", incidentId, author.getId());
        recordId = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    @Test
    void 초안을_지우면_204이고_행은_남은_채_조회되지_않는다() throws Exception {
        // 예전 version이면 충돌
        deleteRecord(authorToken, 5)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("VERSION_CONFLICT"));

        deleteRecord(authorToken, 0).andExpect(status().isNoContent());

        Integer remaining = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM response_record WHERE id = ? AND deleted_at IS NOT NULL", Integer.class, recordId);
        assertThat(remaining).isEqualTo(1);
        mockMvc.perform(get("/api/v1/responses/{id}", recordId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + authorToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void 제출된_기록이면_409로_응답한다() throws Exception {
        // MyBatis가 먼저 읽기 전에 바꿔야 한다 (테스트 트랜잭션 안의 1차 캐시)
        jdbcTemplate.update("UPDATE response_record SET status = 'SUBMITTED' WHERE id = ?", recordId);

        deleteRecord(authorToken, 0)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STATE_CONFLICT"));
    }

    @Test
    void 작성자가_아니거나_품질_담당자면_403으로_응답한다() throws Exception {
        deleteRecord(otherProducerToken, 0)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        deleteRecord(qualityToken, 0)
                .andExpect(status().isForbidden());

        Integer active = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM response_record WHERE id = ? AND deleted_at IS NULL", Integer.class, recordId);
        assertThat(active).isEqualTo(1);
    }

    private ResultActions deleteRecord(String token, int version) throws Exception {
        return mockMvc.perform(delete("/api/v1/responses/{id}", recordId)
                .param("version", String.valueOf(version))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    private Member createMember(String loginId, Role role) {
        Member member = new Member();
        member.setLoginId(loginId);
        member.setPasswordHash("hash");
        member.setName("삭제테스트");
        memberMapper.insert(member);
        jdbcTemplate.update("UPDATE member SET role = ? WHERE id = ?", role.name(), member.getId());
        member.setRole(role);
        return member;
    }
}