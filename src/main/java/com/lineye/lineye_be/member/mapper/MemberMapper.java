package com.lineye.lineye_be.member.mapper;

import com.lineye.lineye_be.member.dto.Member;
import org.apache.ibatis.annotations.Mapper;

import java.util.Optional;

@Mapper
public interface MemberMapper {

    Optional<Member> findByLoginId(String loginId);

    void insert(Member member);
}