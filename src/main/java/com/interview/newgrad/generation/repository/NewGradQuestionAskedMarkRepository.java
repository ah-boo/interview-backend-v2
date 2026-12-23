package com.interview.newgrad.generation.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.interview.newgrad.generation.entity.NewGradQuestionAskedMark;
import com.interview.newgrad.generation.entity.NewGradQuestionAskedMarkKey;

public interface NewGradQuestionAskedMarkRepository extends JpaRepository<NewGradQuestionAskedMark, NewGradQuestionAskedMarkKey> {

    /** 그 면접위원이 그 질문들에 해 둔 표시. 질문 ID 는 1000개 이하로 나눠 넘긴다. */
    List<NewGradQuestionAskedMark> findByUserIdAndQuestionIdIn(String userId, Collection<String> questionIds);
}
