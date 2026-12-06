package com.interview.questionbank;

import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.interview.agentconfig.InterviewType;

public interface QuestionBankRepository
        extends JpaRepository<QuestionBankItem, Long>, JpaSpecificationExecutor<QuestionBankItem> {

    /** 같은 직무에 같은 글의 질문이 이미 있는지(면접에서 담을 때 겹치지 않게). */
    List<QuestionBankItem> findByJobCodeAndText(String jobCode, String text);

    /** 그 에이전트(면접 종류)에 달린 질문 수. */
    long countByAgentId(String agentId);

    /** 에이전트마다 달린 질문 수: [에이전트 id, 질문 수] 가 에이전트마다 한 행. 질문이 없는 에이전트는 행이 없다. */
    @Query("select b.agentId, count(b) from QuestionBankItem b where b.agentId is not null group by b.agentId")
    List<Object[]> countGroupedByAgent();

    /**
     * 그 직무·면접 유형에 쓸 수 있는 질문(공통 포함).
     * 면접 유형이 null 인 질문은 에이전트를 달지 않은 것만 "공통"으로 본다(2026-11-29 검토):
     * 코드가 JOB · PERSONALITY 가 아닌 에이전트에 단 질문도 면접 유형이 null 이라, 그대로 두면 모든 면접에 나간다.
     */
    @Query("select b from QuestionBankItem b where (b.jobCode = :jobCode or b.jobCode is null) "
            + "and (b.interviewType = :interviewType or (b.interviewType is null and b.agentId is null)) order by b.id")
    List<QuestionBankItem> findUsable(@Param("jobCode") String jobCode,
            @Param("interviewType") InterviewType interviewType, Pageable pageable);
}
