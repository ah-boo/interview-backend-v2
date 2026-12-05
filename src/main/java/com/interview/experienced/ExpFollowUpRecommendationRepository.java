package com.interview.experienced;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ExpFollowUpRecommendationRepository extends JpaRepository<ExpFollowUpRecommendation, String> {

    List<ExpFollowUpRecommendation> findByInterviewSessionIdOrderByIdAsc(String interviewSessionId);
}
