package com.interview.experienced.sync.dto;

import lombok.Getter;
import lombok.Setter;

/**
 * 관리자 > 경력의 불러오기 카드가 보여 주는 수(ExperiencedApplicantQueryMapper.countImportView. 2026-12-07).
 * 표마다 줄을 모두 읽어 세던 것을 SQL 의 COUNT 로 바꿨다. 숨기는 지원자의 줄은 세지 않는다(화면의 지원자 목록과 같다).
 */
@Getter
@Setter
public class ExpImportCountRow {
    /** 보이는 지원자(지우지 않은 것 가운데 숨기지 않는 것). */
    private Long applicantCount;
    /** 보이는 지원자 가운데 유형이 없는 지원자(유형이 없어도 30일 뒤 숨긴다. 2026-12-29). */
    private Long untypedCount;
    /** 마지막 면접일 + 숨기는 날수가 지나 숨긴 지원자. */
    private Long hiddenCount;
    /** 보이는 지원자 가운데 마지막 면접일이 오늘 전인 지원자(다시 불러와도 일정을 그대로 둔다). */
    private Long keptCount;
    private Long educationCount;
    private Long workCount;
    private Long researchCount;
    private Long certCount;
    private Long activityCount;
    private Long motivationCount;
    private Long attachmentCount;
    private Long interviewCount;
}
