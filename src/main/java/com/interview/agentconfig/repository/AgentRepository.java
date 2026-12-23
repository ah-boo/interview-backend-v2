package com.interview.agentconfig.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.interview.agentconfig.entity.Agent;

public interface AgentRepository extends JpaRepository<Agent, String> {

    /** 지우지 않은 모든 에이전트. */
    List<Agent> findByDeletedFalse();

    Optional<Agent> findByIdAndDeletedFalse(String id);

    /** 한 유형의 면접 종류, 순서대로. */
    List<Agent> findByApplicantTypeAndDeletedFalseOrderByIdAsc(String applicantType);

    long countByApplicantTypeAndDeletedFalse(String applicantType);
}
