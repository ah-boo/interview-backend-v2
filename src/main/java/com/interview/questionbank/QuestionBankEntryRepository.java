package com.interview.questionbank;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

public interface QuestionBankEntryRepository
        extends JpaRepository<QuestionBankEntry, String>, JpaSpecificationExecutor<QuestionBankEntry> {

    Optional<QuestionBankEntry> findByIdAndDeletedFalse(String id);

    /** 같은 에이전트에 지우지 않은 같은 글이 있는가(설계의 함수 유니크 인덱스 `text` 를 서버가 지킨다). */
    boolean existsByAgentIdAndQuestionTextAndDeletedFalse(String agentId, String questionText);

    /** 그 에이전트의 지우지 않은 질문 수. */
    long countByAgentIdAndDeletedFalse(String agentId);

    /** 에이전트마다 지우지 않은 질문 수: [에이전트 id, 질문 수]. 질문이 없는 에이전트는 행이 없다. */
    @Query("select b.agentId, count(b) from QuestionBankEntry b where b.deleted = false group by b.agentId")
    List<Object[]> countGroupedByAgent();

    /** 그 에이전트의 지우지 않은 질문, 먼저 넣은 순서(면접 방 context 에 싣는다). */
    List<QuestionBankEntry> findByAgentIdAndDeletedFalseOrderByCreatedAtAscIdAsc(String agentId, Pageable pageable);
}
