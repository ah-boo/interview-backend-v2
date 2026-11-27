package com.interview.agentconfig;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface InterviewKindRepository extends JpaRepository<InterviewKind, Long> {

    /** 한 유형의 면접 종류, 순서대로. */
    List<InterviewKind> findByRecruitTypeIdOrderBySortNoAscIdAsc(Long recruitTypeId);

    long countByRecruitTypeId(Long recruitTypeId);

    /** 한 유형 안에서 그 코드의 면접 종류(유형 안에서 코드는 겹치지 않는다). */
    Optional<InterviewKind> findByRecruitTypeIdAndCode(Long recruitTypeId, String code);
}
