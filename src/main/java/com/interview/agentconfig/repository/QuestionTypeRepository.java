package com.interview.agentconfig.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.interview.agentconfig.entity.QuestionType;

public interface QuestionTypeRepository extends JpaRepository<QuestionType, String> {

    /** 한 에이전트의 질문 유형, 우선순위 순. */
    List<QuestionType> findByAgentIdAndDeletedFalseOrderBySortOrderAscIdAsc(String agentId);

    /** 모든 질문 유형, 우선순위 순(에이전트 목록에 붙일 때). */
    List<QuestionType> findByDeletedFalseOrderBySortOrderAscIdAsc();
}
