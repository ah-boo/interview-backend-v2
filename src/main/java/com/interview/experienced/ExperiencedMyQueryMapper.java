package com.interview.experienced;

import java.time.LocalDateTime;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 면접위원 화면(내 경력 면접)의 조회 매퍼(SQL 은 resources/mapper/experienced/ExperiencedMyQueryMapper.xml). */
@Mapper
public interface ExperiencedMyQueryMapper {

    /**
     * 그 사번이 면접위원인 면접(지우지 않은 일정), 일정 번호 순. 지원자 · 방 · AI 리포트 작업을 함께 읽는다.
     * hideBefore: 유형이 있는 지원자의 마지막 면접 시작이 이 시각보다 앞이면 그 지원자의 면접은 뺀다(30일 뒤 숨기기. API 명세 11.2).
     */
    List<ExpMyInterviewRow> findMyInterviews(@Param("employeeNo") String employeeNo, @Param("hideBefore") LocalDateTime hideBefore);

    /** 그 면접들의 면접위원(지우지 않은 줄), 면접 키 · 사번 순. interviewIds 는 1000개 이하로 나눠 넘긴다(Chunks.of). */
    List<ExpInterviewerRow> findInterviewers(@Param("interviewIds") List<String> interviewIds);
}
