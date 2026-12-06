package com.interview.experienced;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ExpQuestionAskedMarkRepository extends JpaRepository<ExpQuestionAskedMark, String> {

    List<ExpQuestionAskedMark> findByEmployeeNumberAndQuestionIdIn(String employeeNumber, Collection<String> questionIds);

    List<ExpQuestionAskedMark> findByEmployeeNumberAndRecommendationIdIn(String employeeNumber, Collection<String> recommendationIds);

    List<ExpQuestionAskedMark> findByQuestionIdIn(Collection<String> questionIds);

    List<ExpQuestionAskedMark> findByRecommendationIdIn(Collection<String> recommendationIds);
}
