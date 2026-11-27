package com.interview.agentconfig;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface QuestionTypeRepository extends JpaRepository<QuestionType, Long> {

    /** 한 면접 종류의 질문 유형, 우선순위 순. */
    List<QuestionType> findByInterviewKindIdOrderByPriorityAscIdAsc(Long interviewKindId);

    /** 모든 질문 유형, 우선순위 순(에이전트 목록에 붙일 때). */
    List<QuestionType> findAllByOrderByPriorityAscIdAsc();
}
