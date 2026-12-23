package com.interview.newgrad.common.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;

import com.interview.newgrad.common.dto.NewGradLastInterviewRow;

/** 면접위원 권한의 근거를 읽는 조회 매퍼(SQL 은 resources/mapper/newgrad/NewGradGrantQueryMapper.xml). */
@Mapper
public interface NewGradGrantQueryMapper {

    /** 면접위원(사번)마다 마감하지 않고 지우지 않은 채용 시즌의 평가위원조 가운데 가장 늦은 면접 시각. 날짜가 없는 조는 세지 않는다. */
    List<NewGradLastInterviewRow> findLastInterviews();
}
