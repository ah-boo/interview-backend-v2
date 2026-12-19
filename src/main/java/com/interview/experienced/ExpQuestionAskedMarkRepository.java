package com.interview.experienced;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ExpQuestionAskedMarkRepository extends JpaRepository<ExpQuestionAskedMark, String> {

    List<ExpQuestionAskedMark> findByUserIdAndQuestionIdIn(String userId, Collection<String> questionIds);

    List<ExpQuestionAskedMark> findByUserIdAndRecommendationIdIn(String userId, Collection<String> recommendationIds);

    List<ExpQuestionAskedMark> findByRecommendationIdIn(Collection<String> recommendationIds);
}
