package com.interview.experienced;

import java.time.LocalDateTime;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 관리자 > 경력 > 지원자 · 질문 목록의 조회 매퍼(SQL 은 resources/mapper/experienced/ExperiencedApplicantQueryMapper.xml).
 * 목록의 건수(질문 요약 · 첨부파일 요약 · 확인 필요 수)는 거르기 전 전체 지원자의 것이라 모든 지원자를 훑어야 한다.
 * 그래서 상태를 가르는 데 필요한 좁은 칸만 읽는다. 모든 조회가 숨기는 지원자의 것을 뺀다: hideBefore = (오늘 - app.experienced.hide-days) 0시.
 */
@Mapper
public interface ExperiencedApplicantQueryMapper {

    /** 지원자(지우지 않은 것. 숨기는 지원자는 뺀다), 지원자 ID 순: applicantNumber, name, applicantType. */
    List<ExpApplicantStateRow> findApplicants(@Param("hideBefore") LocalDateTime hideBefore);

    /** 그 지원자들의 면접 일정(지우지 않은 것), 일정 번호 순: scheduleNumber, interviewId, applicantNumber, interviewKindCode, startAt, matchStatus, agentId. */
    List<ExpApplicantStateRow> findSchedules(@Param("hideBefore") LocalDateTime hideBefore);

    /** 그 지원자들의 첨부파일(지우지 않은 것), 지원자 ID · 순번 순: applicantNumber, sequenceNumber, extractionStatus, extractionMethod, fileKind, failureReason. 뽑은 글은 읽지 않는다. */
    List<ExpApplicantStateRow> findAttachments(@Param("hideBefore") LocalDateTime hideBefore);
}
