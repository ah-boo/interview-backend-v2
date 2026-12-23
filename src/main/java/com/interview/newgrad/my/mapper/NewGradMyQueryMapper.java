package com.interview.newgrad.my.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.interview.newgrad.my.dto.NewGradMyGroupRow;

/**
 * 면접위원 > 내 신입 조 목록의 조회 매퍼(SQL 은 resources/mapper/newgrad/NewGradMyQueryMapper.xml).
 * 셋 모두 "진행 중(OPEN)이고 지우지 않은 채용 시즌에서 그 사번이 면접위원으로 들어 있는 조"의 것만 읽는다.
 */
@Mapper
public interface NewGradMyQueryMapper {

    /** 내 조: recruitmentId, interviewKindCode, groupCode, interviewAt. */
    List<NewGradMyGroupRow> findMyGroups(@Param("employeeNo") String employeeNo);

    /** 내 조의 지원자(조마다 순번 순): 조의 키 + applicantNumber, interviewOrder, fileApplicantName, 지원자 표의 이름 · 부문 · 직군 · 전공계열. */
    List<NewGradMyGroupRow> findSeats(@Param("employeeNo") String employeeNo);

    /** 내 조의 면접위원(조마다 사번 순): 조의 키 + userId. */
    List<NewGradMyGroupRow> findMembers(@Param("employeeNo") String employeeNo);
}
