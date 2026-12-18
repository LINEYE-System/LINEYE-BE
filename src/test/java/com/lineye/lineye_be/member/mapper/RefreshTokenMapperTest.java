package com.lineye.lineye_be.member.mapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.annotation.Transactional;
import com.lineye.lineye_be.TestcontainersConfiguration;
import com.lineye.lineye_be.member.dto.Member;
import com.lineye.lineye_be.member.dto.RefreshToken;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@Transactional
class RefreshTokenMapperTest {

    private static final String HASH_A = "a".repeat(64);
    private static final String HASH_B = "b".repeat(64);

    @Autowired
    private RefreshTokenMapper refreshTokenMapper;

    @Autowired
    private MemberMapper memberMapper;

    private Long memberId;

    @BeforeEach
    void setUp() {
        Member member = new Member();
        member.setLoginId("token01");
        member.setPasswordHash("hash");
        member.setName("토큰테스트");
        memberMapper.insert(member);
        memberId = member.getId();
    }

    @Test
    void 저장한_토큰을_해시로_조회할_수_있다() {
        OffsetDateTime expiresAt = OffsetDateTime.now().plusDays(7).truncatedTo(ChronoUnit.MICROS);
        refreshTokenMapper.insert(newToken(memberId, HASH_A, expiresAt));

        RefreshToken found = refreshTokenMapper.findByTokenHash(HASH_A).orElseThrow();

        assertThat(found.getId()).isNotNull();
        assertThat(found.getMemberId()).isEqualTo(memberId);
        assertThat(found.getExpiresAt().toInstant()).isEqualTo(expiresAt.toInstant());
        assertThat(found.getCreatedAt()).isNotNull();
    }

    @Test
    void 없는_해시를_조회하면_비어_있다() {
        assertThat(refreshTokenMapper.findByTokenHash(HASH_A)).isEmpty();
    }

    @Test
    void 해시로_지우면_한_번만_지워진다() {
        refreshTokenMapper.insert(newToken(memberId, HASH_A, OffsetDateTime.now().plusDays(7)));

        assertThat(refreshTokenMapper.deleteByTokenHash(HASH_A)).isEqualTo(1);
        assertThat(refreshTokenMapper.deleteByTokenHash(HASH_A)).isZero();
        assertThat(refreshTokenMapper.findByTokenHash(HASH_A)).isEmpty();
    }

    @Test
    void 회원의_토큰을_모두_지운다() {
        refreshTokenMapper.insert(newToken(memberId, HASH_A, OffsetDateTime.now().plusDays(7)));
        refreshTokenMapper.insert(newToken(memberId, HASH_B, OffsetDateTime.now().plusDays(7)));

        assertThat(refreshTokenMapper.deleteByMemberId(memberId)).isEqualTo(2);
        assertThat(refreshTokenMapper.findByTokenHash(HASH_B)).isEmpty();
    }

    @Test
    void 같은_해시는_두_번_저장할_수_없다() {
        refreshTokenMapper.insert(newToken(memberId, HASH_A, OffsetDateTime.now().plusDays(7)));

        assertThatThrownBy(() -> refreshTokenMapper.insert(newToken(memberId, HASH_A, OffsetDateTime.now().plusDays(7))))
                .isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void 없는_회원의_토큰은_저장할_수_없다() {
        assertThatThrownBy(() -> refreshTokenMapper.insert(newToken(-1L, HASH_A, OffsetDateTime.now().plusDays(7))))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private RefreshToken newToken(Long memberId, String tokenHash, OffsetDateTime expiresAt) {
        RefreshToken token = new RefreshToken();
        token.setMemberId(memberId);
        token.setTokenHash(tokenHash);
        token.setExpiresAt(expiresAt);
        return token;
    }
}