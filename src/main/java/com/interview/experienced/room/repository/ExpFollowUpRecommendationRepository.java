package com.interview.experienced.room.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.interview.experienced.room.entity.ExpFollowUpRecommendation;

public interface ExpFollowUpRecommendationRepository extends JpaRepository<ExpFollowUpRecommendation, String> {

    List<ExpFollowUpRecommendation> findByInterviewSessionIdOrderByIdAsc(String interviewSessionId);

    /** 방 안에서 Agent 의 추천 키(clientId)가 같은 줄이 있는가. */
    boolean existsByInterviewSessionIdAndAgentRecommendationKey(String interviewSessionId, String agentRecommendationKey);
}
