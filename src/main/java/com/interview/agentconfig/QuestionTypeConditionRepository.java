package com.interview.agentconfig;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface QuestionTypeConditionRepository extends JpaRepository<QuestionTypeCondition, Long> {

    List<QuestionTypeCondition> findByQuestionTypeIdOrderByIdAsc(Long questionTypeId);

    /** IN 에 넣는 ID 는 Chunks.of 로 나눠서 부른다. */
    List<QuestionTypeCondition> findByQuestionTypeIdInOrderByIdAsc(Collection<Long> questionTypeIds);
}
