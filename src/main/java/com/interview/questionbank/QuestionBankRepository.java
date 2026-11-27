package com.interview.questionbank;

import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.interview.interview.InterviewType;

public interface QuestionBankRepository
        extends JpaRepository<QuestionBankItem, Long>, JpaSpecificationExecutor<QuestionBankItem> {

    /** 같은 직무에 같은 글의 질문이 이미 있는지(면접에서 담을 때 겹치지 않게). */
    List<QuestionBankItem> findByJobCodeAndText(String jobCode, String text);

    /** 그 에이전트(면접 종류)에 달린 질문 수. */
    long countByAgentId(Long agentId);

    /** 에이전트마다 달린 질문 수: [에이전트 id, 질문 수] 가 에이전트마다 한 행. 질문이 없는 에이전트는 행이 없다. */
    @Query("select b.agentId, count(b) from QuestionBankItem b where b.agentId is not null group by b.agentId")
    List<Object[]> countGroupedByAgent();

    /** 그 직무·면접 유형에 쓸 수 있는 질문(공통 포함). */
    @Query("select b from QuestionBankItem b where (b.jobCode = :jobCode or b.jobCode is null) "
            + "and (b.interviewType = :interviewType or b.interviewType is null) order by b.id")
    List<QuestionBankItem> findUsable(@Param("jobCode") String jobCode,
            @Param("interviewType") InterviewType interviewType, Pageable pageable);
}
