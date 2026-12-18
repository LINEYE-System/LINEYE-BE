package com.lineye.lineye_be.member.mapper;

import com.lineye.lineye_be.member.dto.Member;
import org.apache.ibatis.annotations.Mapper;

import java.util.Optional;

@Mapper
public interface MemberMapper {

    Optional<Member> findByLoginId(String loginId);

    Optional<Member> findById(Long id);
    
    void insert(Member member);
}