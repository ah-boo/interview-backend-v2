package com.interview.newgrad.schedule.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.interview.newgrad.applicant.dto.NewGradApplicantRefRow;

/** 관리자 > 신입 > 면접 일정의 조회 매퍼(SQL 은 resources/mapper/newgrad/NewGradScheduleQueryMapper.xml). */
@Mapper
public interface NewGradScheduleQueryMapper {

    /**
     * 그 채용 시즌의 지원자(지우지 않은 것), 접수번호 순: 일정 화면이 쓰는 칸만(이름 · 지원부문 · 지원직군은 신입 지원자 표, 전공계열은 기본사항 표).
     * 기본사항 줄이 없으면 전공계열은 null 이다.
     */
    List<NewGradApplicantRefRow> findApplicants(@Param("recruitmentId") String recruitmentId);
}
