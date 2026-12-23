package com.interview.experienced.room.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.interview.experienced.room.entity.ExpInterviewUtterance;

public interface ExpInterviewUtteranceRepository extends JpaRepository<ExpInterviewUtterance, String> {

    List<ExpInterviewUtterance> findByInterviewSessionIdOrderBySequenceNumberAsc(String interviewSessionId);

    List<ExpInterviewUtterance> findByInterviewSessionIdAndTranscriptSourceAndDeletedFalseOrderBySequenceNumberAsc(String interviewSessionId,
            String transcriptSource);

    List<ExpInterviewUtterance> findByInterviewSessionIdAndTranscriptSourceAndSequenceNumberIn(String interviewSessionId, String transcriptSource,
            Collection<Integer> sequenceNumbers);

    /** 다시 받아 적은 말을 통째로 바꿀 때 앞의 것을 지운다(순번이 다시 매겨지므로 지움 표시가 아니라 줄을 지운다). */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from ExpInterviewUtterance u where u.interviewSessionId = :sessionId and u.transcriptSource = :source")
    int deleteBySessionAndSource(@Param("sessionId") String sessionId, @Param("source") String source);
}
