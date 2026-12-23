package com.interview.experienced.common.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;

import com.interview.experienced.common.dto.ExpLastInterviewRow;

/** 면접위원 권한의 근거를 읽는 조회 매퍼(SQL 은 resources/mapper/experienced/ExperiencedGrantQueryMapper.xml). */
@Mapper
public interface ExperiencedGrantQueryMapper {

    /** 면접위원(사번)마다 지우지 않은 경력 면접 일정 가운데 가장 늦은 시작 시각. 일정에 든 적이 없는 사람은 없다. */
    List<ExpLastInterviewRow> findLastInterviews();
}
