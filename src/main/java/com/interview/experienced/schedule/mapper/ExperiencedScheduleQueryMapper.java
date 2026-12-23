package com.interview.experienced.schedule.mapper;

import java.time.LocalDateTime;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.interview.experienced.applicant.dto.ExpApplicantRefRow;
import com.interview.experienced.schedule.dto.ExpInterviewerRow;
import com.interview.experienced.schedule.dto.ExpScheduleCountRow;
import com.interview.experienced.schedule.dto.ExpScheduleRow;

/**
 * 관리자 > 경력 > 면접 일정의 조회 매퍼(SQL 은 resources/mapper/experienced/ExperiencedScheduleQueryMapper.xml).
 * 모든 조회가 숨기는 지원자의 것을 뺀다: hideBefore = (오늘 - app.experienced.hide-days) 0시. 규칙은 XML 의 주석.
 */
@Mapper
public interface ExperiencedScheduleQueryMapper {

    /**
     * 면접 일정(지우지 않은 것), 일정 번호 순. 지원자 · 방을 함께 읽는다.
     * namePattern: 이름 · 지원자 ID 를 견줄 LIKE 무늬(소문자. 없으면 null). dayStart 부터 · dayEnd 앞까지(각각 없으면 null. 2026-12-07 부터 따로 줄 수 있다: 기간).
     */
    List<ExpScheduleRow> findSchedule(@Param("namePattern") String namePattern, @Param("dayStart") LocalDateTime dayStart,
            @Param("dayEnd") LocalDateTime dayEnd, @Param("hideBefore") LocalDateTime hideBefore);

    /** 끝난 면접(방이 ENDED 인 것)의 일정, 일정 번호 순. AI 리포트 목록이 쓴다. 숨기는 지원자의 것은 빠지므로 쌓인 전체가 아니라 요즘 것만 온다. */
    List<ExpScheduleRow> findEnded(@Param("hideBefore") LocalDateTime hideBefore);

    /** 그 면접들의 면접위원(지우지 않은 줄), 면접 키 · 사번 순. interviewIds 는 1000개 이하로 나눠 넘긴다(Chunks.of). */
    List<ExpInterviewerRow> findInterviewers(@Param("interviewIds") List<String> interviewIds);

    /** 날짜별 면접 수(dayStart, rowCount). 검색어에 맞는 것만 센다. */
    List<ExpScheduleCountRow> countByDay(@Param("namePattern") String namePattern, @Param("hideBefore") LocalDateTime hideBefore);

    /** 면접 종류 코드 · 지원자의 유형별 면접 수(interviewKindCode, applicantType, rowCount, firstScheduleNumber). 전체에서 센다. */
    List<ExpScheduleCountRow> countByKindAndType(@Param("hideBefore") LocalDateTime hideBefore);

    /** 전체 면접 수와 면접일 수(rowCount, dayCount). */
    ExpScheduleCountRow countAll(@Param("hideBefore") LocalDateTime hideBefore);

    /** 일정에 들어 있는 면접위원 수(사번이 다른 것). */
    long countInterviewers(@Param("hideBefore") LocalDateTime hideBefore);

    /** 지원자 수와, 그 가운데 면접일이 지난 지원자 수(applicantCount, keptCount). todayStart: 오늘 0시. */
    ExpScheduleCountRow countApplicants(@Param("hideBefore") LocalDateTime hideBefore, @Param("todayStart") LocalDateTime todayStart);

    /** 면접 일정이 없는 지원자(지원자 번호 순). */
    List<ExpApplicantRefRow> findUnscheduled();
}
