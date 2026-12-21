package com.lineye.lineye_be.report.controller;

import static org.hamcrest.Matchers.empty;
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
import org.springframework.transaction.annotation.Transactional;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ResponseQueryTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MemberMapper memberMapper;

    @Autowired
    private TokenService tokenService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Member author;
    private String qualityToken;
    private Long draftId;
    private Long submittedId;
    private Long deletedId;

    // 대응 건 2개(M01, M02)에 기록 3개: 작성 중 / 제출됨 / 삭제됨
    @BeforeEach
    void setUp() {
        author = createMember("query01", Role.PRODUCTION);
        qualityToken = tokenService.createAccessToken(createMember("query02", Role.QUALITY));

        Long incident1 = insertIncident("M01", "IN_PROGRESS");
        Long incident2 = insertIncident("M02", "SUBMITTED");
        deletedId = insertRecord(incident1, "지운 초안", "DRAFT", "2026-12-18 09:00:00+09:00", true);
        draftId = insertRecord(incident1, "토크 점검", "DRAFT", "2026-12-18 10:00:00+09:00", false);
        submittedId = insertRecord(incident2, "시간 점검", "SUBMITTED", "2026-12-19 10:00:00+09:00", false);
    }

    @Test
    void 품질_담당자도_다른_사람의_기록_상세를_볼_수_있다() throws Exception {
        mockMvc.perform(get("/api/v1/responses/{id}", draftId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + qualityToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(String.valueOf(draftId)))
                .andExpect(jsonPath("$.machineId").value("M01"))
                .andExpect(jsonPath("$.inspectionNote").value("점검 내용"))
                .andExpect(jsonPath("$.authorId").value(String.valueOf(author.getId())))
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.version").value(0))
                .andExpect(jsonPath("$.createdAt").value("2026-12-18T10:00:00+09:00"));
    }

    @Test
    void 상세에_검토_이력이_제출_순서대로_보인다() throws Exception {
        Member reviewer = createMember("query03", Role.QUALITY);
        // 1번째 제출(v1)은 반려됨, 2번째 제출(v3)은 검토 대기
        jdbcTemplate.update("""
                INSERT INTO report_submission (response_id, submitted_by, submitted_version, snapshot, submitted_at,
                                               reviewed_by, decision, comment, reviewed_at)
                VALUES (?, ?, 1, JSON_OBJECT(), '2026-12-19 10:30:00+09:00',
                        ?, 'REJECT', '원인 근거를 보완해 주세요.', '2026-12-19 11:00:00+09:00'),
                       (?, ?, 3, JSON_OBJECT(), '2026-12-19 13:00:00+09:00', NULL, NULL, NULL, NULL)""",
                submittedId, author.getId(), reviewer.getId(), submittedId, author.getId());

        mockMvc.perform(get("/api/v1/responses/{id}", submittedId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + qualityToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(String.valueOf(submittedId)))
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.reviews.length()").value(2))
                .andExpect(jsonPath("$.reviews[0].submittedVersion").value(1))
                .andExpect(jsonPath("$.reviews[0].decision").value("REJECT"))
                .andExpect(jsonPath("$.reviews[0].comment").value("원인 근거를 보완해 주세요."))
                .andExpect(jsonPath("$.reviews[0].reviewerId").value(String.valueOf(reviewer.getId())))
                .andExpect(jsonPath("$.reviews[0].reviewedAt").value("2026-12-19T11:00:00+09:00"))
                .andExpect(jsonPath("$.reviews[1].submittedVersion").value(3))
                .andExpect(jsonPath("$.reviews[1].decision").doesNotExist());

        // 제출한 적 없는 초안은 빈 배열
        mockMvc.perform(get("/api/v1/responses/{id}", draftId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + qualityToken))
                .andExpect(jsonPath("$.reviews", empty()));
    }

    @Test
    void 삭제된_기록이나_없는_기록은_404로_응답한다() throws Exception {
        mockMvc.perform(get("/api/v1/responses/{id}", deletedId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + qualityToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        mockMvc.perform(get("/api/v1/responses/{id}", 999999)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + qualityToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void 목록은_삭제를_빼고_최신순이며_조건으로_거를_수_있다() throws Exception {
        String authorId = String.valueOf(author.getId());

        // 작성자 조건만: 삭제 제외 2건, 최신순
        mockMvc.perform(get("/api/v1/responses").param("authorId", authorId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + qualityToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items[0].id").value(String.valueOf(submittedId)))
                .andExpect(jsonPath("$.items[1].id").value(String.valueOf(draftId)))
                .andExpect(jsonPath("$.items[0].authorName").value("조회테스트"))
                .andExpect(jsonPath("$.items[0].inspectionNote").doesNotExist());

        // 상태 + 제목 검색
        mockMvc.perform(get("/api/v1/responses").param("authorId", authorId)
                        .param("status", "SUBMITTED").param("q", "시간")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + qualityToken))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value(String.valueOf(submittedId)));

        // 설비 + 기간 [from, to): 12-18 10:00은 포함, 12-19 10:00은 to와 같아서 제외
        mockMvc.perform(get("/api/v1/responses").param("authorId", authorId)
                        .param("from", "2026-12-18T10:00:00+09:00").param("to", "2026-12-19T10:00:00+09:00")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + qualityToken))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value(String.valueOf(draftId)));
    }

    private Long insertIncident(String machineId, String status) {
        jdbcTemplate.update("""
                INSERT INTO incident (machine_id, status, assignee_id, first_at, last_at, version)
                VALUES (?, ?, ?, '2026-12-18 08:00:00+09:00', '2026-12-18 08:00:00+09:00', 1)""",
                machineId, status, author.getId());
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private Long insertRecord(Long incidentId, String title, String status, String createdAt, boolean deleted) {
        jdbcTemplate.update("""
                INSERT INTO response_record (incident_id, author_id, title, inspection_note, action_note,
                                             status, created_at, updated_at, deleted_at)
                VALUES (?, ?, ?, '점검 내용', '조치 내용', ?, ?, ?, IF(?, CURRENT_TIMESTAMP(6), NULL))""",
                incidentId, author.getId(), title, status, createdAt, createdAt, deleted);
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private Member createMember(String loginId, Role role) {
        Member member = new Member();
        member.setLoginId(loginId);
        member.setPasswordHash("hash");
        member.setName("조회테스트");
        memberMapper.insert(member);
        jdbcTemplate.update("UPDATE member SET role = ? WHERE id = ?", role.name(), member.getId());
        member.setRole(role);
        return member;
    }
}