package com.interview.newgrad.schedule.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.interview.newgrad.schedule.entity.NewGradApplicantSchedule;
import com.interview.newgrad.schedule.entity.NewGradApplicantScheduleKey;

/** 지원자 일정. 지우기는 줄을 실제로 지운다(다시 올리기 · 조 고치기). 지운 뒤 영속성 컨텍스트를 비운다: 같은 키의 새 줄을 바로 넣기 때문이다. */
public interface NewGradApplicantScheduleRepository extends JpaRepository<NewGradApplicantSchedule, NewGradApplicantScheduleKey> {

    List<NewGradApplicantSchedule> findByRecruitmentIdAndDeletedFalse(String recruitmentId);

    List<NewGradApplicantSchedule> findByRecruitmentIdInAndDeletedFalse(Collection<String> recruitmentIds);

    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from NewGradApplicantSchedule e where e.recruitmentId = :recruitmentId and e.interviewKindCode = :kind and e.applicantNumber in :applicantNumbers")
    int deleteApplicants(@Param("recruitmentId") String recruitmentId, @Param("kind") String kind, @Param("applicantNumbers") Collection<String> applicantNumbers);

    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from NewGradApplicantSchedule e where e.recruitmentId = :recruitmentId and e.interviewKindCode = :kind and e.groupCode in :groupCodes")
    int deleteGroups(@Param("recruitmentId") String recruitmentId, @Param("kind") String kind, @Param("groupCodes") Collection<String> groupCodes);

    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from NewGradApplicantSchedule e where e.recruitmentId = :recruitmentId")
    int deleteAllOf(@Param("recruitmentId") String recruitmentId);
}
