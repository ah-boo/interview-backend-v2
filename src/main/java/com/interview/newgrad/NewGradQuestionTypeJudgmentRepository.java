package com.interview.newgrad;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface NewGradQuestionTypeJudgmentRepository extends JpaRepository<NewGradQuestionTypeJudgment, NewGradQuestionTypeJudgmentKey> {

    List<NewGradQuestionTypeJudgment> findByQuestionSetIdInAndDeletedFalse(Collection<String> questionSetIds);
}
