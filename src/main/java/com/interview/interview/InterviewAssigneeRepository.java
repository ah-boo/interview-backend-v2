package com.interview.interview;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InterviewAssigneeRepository extends JpaRepository<InterviewAssignee, Long> {

    List<InterviewAssignee> findByInterviewIdOrderByIdAsc(Long interviewId);

    List<InterviewAssignee> findByInterviewIdIn(Collection<Long> interviewIds);

    List<InterviewAssignee> findByUserId(Long userId);

    boolean existsByInterviewIdAndUserId(Long interviewId, Long userId);

    @Query("select a from InterviewAssignee a where a.interviewId in "
            + "(select i.id from Interview i where i.recruitmentId = :recruitmentId)")
    List<InterviewAssignee> findByRecruitmentId(@Param("recruitmentId") Long recruitmentId);

    /** 면접위원별 · 구분별 가장 늦은 면접 일정. 일정이 없는 면접과 주어진 상태(취소)의 면접은 뺀다. */
    @Query("select new com.interview.interview.AssigneeLastSchedule(a.userId, i.track, max(i.scheduledAt)) "
            + "from InterviewAssignee a, Interview i where i.id = a.interviewId and i.scheduledAt is not null "
            + "and i.status <> :excluded group by a.userId, i.track")
    List<AssigneeLastSchedule> findLastScheduleByAssignee(@Param("excluded") InterviewStatus excluded);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from InterviewAssignee a where a.interviewId = :interviewId")
    void deleteByInterviewId(@Param("interviewId") Long interviewId);
}
