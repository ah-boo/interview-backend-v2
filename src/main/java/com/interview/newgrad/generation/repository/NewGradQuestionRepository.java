package com.interview.newgrad.generation.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.interview.newgrad.generation.entity.NewGradQuestion;

public interface NewGradQuestionRepository extends JpaRepository<NewGradQuestion, String> {

    List<NewGradQuestion> findByQuestionSetIdInAndDeletedFalse(Collection<String> questionSetIds);

    /** 묶음마다 준비된 질문(꼬리 질문이 아닌 것)의 수: [묶음 ID, 수]. */
    @Query("select q.questionSetId, count(q) from NewGradQuestion q where q.questionSetId in :ids and q.parentQuestionId is null"
            + " and q.deleted = false group by q.questionSetId")
    List<Object[]> countMains(@Param("ids") Collection<String> questionSetIds);
}
