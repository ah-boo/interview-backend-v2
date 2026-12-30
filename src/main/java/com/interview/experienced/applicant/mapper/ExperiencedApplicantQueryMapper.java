package com.interview.experienced.applicant.mapper;

import java.time.LocalDateTime;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.interview.experienced.applicant.dto.ExpApplicantStateRow;
import com.interview.experienced.generation.dto.ExpReportStateRow;
import com.interview.experienced.generation.dto.ExpSetCountRow;
import com.interview.experienced.sync.dto.ExpImportCountRow;

/**
 * 관리자 > 경력 > 지원자 목록의 조회 매퍼(SQL 은 resources/mapper/experienced/ExperiencedApplicantQueryMapper.xml).
 * 목록의 건수(질문 요약 · 첨부파일 요약 · 확인 필요 수)는 거르기 전 전체 지원자의 것이라 모든 지원자를 훑어야 한다.
 * 그래서 상태를 가르는 데 필요한 좁은 칸만 읽는다. 모든 조회가 숨기는 지원자의 것을 뺀다: hideBefore = (오늘 - app.experienced.hide-days) 0시.
 */
@Mapper
public interface ExperiencedApplicantQueryMapper {

    /** 지원자(지우지 않은 것. 숨기는 지원자는 뺀다), 지원자 ID 순: applicantNumber, name, applicantType. */
    List<ExpApplicantStateRow> findApplicants(@Param("hideBefore") LocalDateTime hideBefore);

    /** 그 지원자들의 면접 일정(지우지 않은 것), 일정 번호 순: scheduleNumber, interviewId, applicantNumber, interviewKindCode, startAt, endAt, matchStatus, agentId. */
    List<ExpApplicantStateRow> findSchedules(@Param("hideBefore") LocalDateTime hideBefore);

    /** 그 지원자들의 첨부파일(지우지 않은 것), 지원자 ID · 순번 순: applicantNumber, sequenceNumber, extractionStatus, extractionMethod, fileKind, failureReason. 뽑은 글은 읽지 않는다. */
    List<ExpApplicantStateRow> findAttachments(@Param("hideBefore") LocalDateTime hideBefore);

    /** 사전 리포트 줄(지우지 않은 것)의 상태 칸만. 지원자 탭의 "사전 리포트 생성 상태" 요약이 쓴다. */
    List<ExpReportStateRow> findReportStates();

    /** 면접 종류별 리포트 줄(지우지 않은 것)의 상태 칸만. 줄의 ID 는 preInterviewReportId 에, 에이전트는 agentId 에 온다(2026-12-30). */
    List<ExpReportStateRow> findKindReportStates();

    /**
     * 불러오기 카드의 수(2026-12-07): 보이는 지원자 · 유형 없는 지원자 · 숨긴 지원자 · 면접일이 지난 지원자, 표마다 보이는 지원자의 줄 수.
     * todayStart = 오늘 0시(마지막 면접일이 오늘 전인가).
     */
    ExpImportCountRow countImportView(@Param("hideBefore") LocalDateTime hideBefore, @Param("todayStart") LocalDateTime todayStart);

    /**
     * 지금 쓰는 기본 묶음(지우지 않은 것)마다 준비된 질문(꼬리 질문이 아니고 지우지 않은 것)의 수. 질문이 없는 묶음은 나오지 않는다(2026-12-07).
     * 많은 지원자의 질문 상태(지원자 목록)를 볼 때 묶음 ID 를 나눠 여러 번 세지 않게 한 번에 센다.
     */
    List<ExpSetCountRow> countMainsOfCurrentSets();
}
