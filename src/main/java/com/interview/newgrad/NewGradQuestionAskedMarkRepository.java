package com.interview.newgrad;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface NewGradQuestionAskedMarkRepository extends JpaRepository<NewGradQuestionAskedMark, NewGradQuestionAskedMarkKey> {

    /** 그 면접위원이 그 질문들에 해 둔 표시. 질문 ID 는 1000개 이하로 나눠 넘긴다. */
    List<NewGradQuestionAskedMark> findByEmployeeNumberAndQuestionIdIn(String employeeNumber, Collection<String> questionIds);
}
