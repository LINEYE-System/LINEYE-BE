package com.lineye.lineye_be.member.mapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.annotation.Transactional;
import com.lineye.lineye_be.TestcontainersConfiguration;
import com.lineye.lineye_be.member.dto.Member;
import com.lineye.lineye_be.member.dto.Role;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@Transactional
class MemberMapperTest {

    @Autowired
    private MemberMapper memberMapper;

    @Test
    void 저장한_회원을_조회하면_기본값이_채워져_있다() {
        Member member = newMember("test01");
        memberMapper.insert(member);

        Member found = memberMapper.findByLoginId("test01").orElseThrow();

        assertThat(found.getId()).isNotNull().isEqualTo(member.getId());
        assertThat(found.getPasswordHash()).isEqualTo("hash");
        assertThat(found.getName()).isEqualTo("테스트");
        assertThat(found.getRole()).isEqualTo(Role.PRODUCTION);
        assertThat(found.isActive()).isTrue();
        assertThat(found.getCreatedAt()).isNotNull();
    }

    @Test
    void 없는_아이디를_조회하면_비어_있다() {
        assertThat(memberMapper.findByLoginId("nobody")).isEmpty();
    }

    @Test
    void id로_회원을_조회할_수_있다() {
        Member member = newMember("test01");
        memberMapper.insert(member);

        Member found = memberMapper.findById(member.getId()).orElseThrow();

        assertThat(found.getLoginId()).isEqualTo("test01");
        assertThat(memberMapper.findById(-1L)).isEmpty();
    }
    
    @Test
    void 같은_아이디를_두_번_저장하면_예외가_난다() {
        memberMapper.insert(newMember("test01"));

        assertThatThrownBy(() -> memberMapper.insert(newMember("test01")))
                .isInstanceOf(DuplicateKeyException.class);
    }

    private Member newMember(String loginId) {
        Member member = new Member();
        member.setLoginId(loginId);
        member.setPasswordHash("hash");
        member.setName("테스트");
        return member;
    }
}