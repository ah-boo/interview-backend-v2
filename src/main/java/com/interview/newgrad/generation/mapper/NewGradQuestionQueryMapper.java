package com.interview.newgrad.generation.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.interview.newgrad.generation.dto.NewGradReportStateRow;
import com.interview.newgrad.generation.dto.NewGradSetCountRow;

/** 신입 질문의 조회 매퍼(SQL 은 resources/mapper/newgrad/NewGradQuestionQueryMapper.xml). */
@Mapper
public interface NewGradQuestionQueryMapper {

    /**
     * 그 채용 시즌의 지금 쓰는 기본 묶음(지우지 않은 것)마다 준비된 질문(꼬리 질문이 아니고 지우지 않은 것)의 수. 질문이 없는 묶음은 나오지 않는다.
     * 시즌 전체의 질문 상태(지원자 목록 · 저녁 자동 생성 · 질문 내려받기)가 쓴다.
     */
    List<NewGradSetCountRow> countMainsOfSeason(@Param("recruitmentId") String recruitmentId);

    /** 그 채용 시즌의 사전 리포트 줄(지우지 않은 것)의 상태 칸만. 지원자 탭의 "사전 리포트 생성 상태" 요약이 쓴다. */
    List<NewGradReportStateRow> findReportStatesOfSeason(@Param("recruitmentId") String recruitmentId);

    /** 그 채용 시즌의 면접 종류별 리포트 줄(지우지 않은 것)의 상태 칸만. 줄의 ID 는 preInterviewReportId 에, 에이전트는 agentId 에 담는다(2026-12-18). */
    List<NewGradReportStateRow> findKindReportStatesOfSeason(@Param("recruitmentId") String recruitmentId);
}
